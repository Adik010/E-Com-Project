"""Launch the local study on loopback. No provider accounts, MySQL or discovery required."""
import argparse
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import time
from urllib.request import urlopen
from urllib.error import HTTPError

ROOT = Path(__file__).resolve().parents[1]
LOGS = ROOT / ".wissal-run"
WEB = ROOT / "storefront"
SERVICES = {
    "auth": (19086, "com.auth.AuthApplication"),
    "product-service": (19082, "com.product_service.ProductServiceApplication"),
    "cart-service": (19083, "com.cart_service.CartServiceApplication"),
    "order-service": (19084, "com.order_service.OrderServiceApplication"),
    "api-gateway": (19080, "com.api_gateway.ApiGatewayApplication"),
}


def url(module):
    return "http://127.0.0.1:" + str(SERVICES[module][0])


def build():
    for module in SERVICES:
        directory = ROOT / module
        mvn = shutil.which("mvn")
        cmd = [mvn] if mvn else (["mvnw.cmd"] if os.name == "nt" else ["sh", "mvnw"])
        subprocess.run(cmd + ["-B", "-ntp", "compile", "dependency:build-classpath",
                              "-DincludeScope=test", "-Dmdep.outputFile=target/demo-classpath.txt"],
                       cwd=directory, check=True)
    for command in ["ci", "run build"]:
        subprocess.run([shutil.which("npm") or "npm", *command.split()], cwd=WEB, check=True)


def options(module):
    # Explicitly override datasource and service URLs. Never seed a configured application DB.
    args = ["--server.address=127.0.0.1", "--server.port=" + str(SERVICES[module][0]),
            "--spring.cloud.discovery.enabled=false", "--eureka.client.enabled=false",
            "--spring.boot.admin.client.enabled=false", "--logging.level.root=WARN",
            "--spring.devtools.restart.enabled=false", "--spring.main.banner-mode=off"]
    if module == "api-gateway":
        args.append("--spring.web.resources.static-locations=" +
                    (WEB / "dist/storefront/browser").as_uri() + "/")
        for i, service in enumerate(list(SERVICES)[:-1]):
            route = f"--spring.cloud.gateway.server.webflux.routes[{i}]."
            args.extend([route + "id=" + service, route + "uri=" + url(service),
                         route + "predicates[0]=Path=/api/v1/" + service.split("-")[0] + "/**"])
        return args
    args.extend(["--spring.datasource.url=jdbc:h2:mem:demo;MODE=MySQL;NON_KEYWORDS=USER",
                 "--spring.datasource.driver-class-name=org.h2.Driver", "--spring.datasource.username=sa",
                 "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=create-drop",
                 "--spring.jpa.show-sql=false", "--spring.flyway.enabled=false",
                 "--spring.cloud.openfeign.client.config.default.readTimeout=10000"])
    for client in ["auth", "cart-service", "product-service", "cartIdentity"]:
        target = "auth" if client == "cartIdentity" else client
        args.append(f"--spring.cloud.openfeign.client.config.{client}.url=" + url(target))
    if module == "product-service":
        args.extend(["--aws.access-key=demo", "--aws.secret-key=demo", "--aws.region=us-east-1",
                     "--aws.bucket-name=unused-local-demo", "--catalogue.cache.enabled=false"])
    seed = ROOT / "scripts/demo" / (module + ".sql")
    if seed.exists():
        args.extend(["--spring.jpa.defer-datasource-initialization=true", "--spring.sql.init.mode=always",
                     "--spring.sql.init.data-locations=" + seed.as_uri()])
    return args


def serve(check):
    LOGS.mkdir(exist_ok=True)
    for module, (port, _) in SERVICES.items():
        with socket.socket() as probe:
            try:
                probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                probe.bind(("127.0.0.1", port))
            except OSError as error:
                raise SystemExit(f"Local port {port} is unavailable for {module}") from error
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(
        ("SPRING_", "AWS_", "EUREKA_", "DB_", "REDIS_", "MANAGEMENT_", "SERVER_"))}
    env.update(JWT_SECRET=secrets.token_urlsafe(48), INTERNAL_KEY=secrets.token_urlsafe(48),
               METRICS_PORT="0", AWS_EC2_METADATA_DISABLED="true")
    running = {}
    try:
        for module, (_, main) in SERVICES.items():
            target = ROOT / module / "target"
            cp = str(target / "classes") + os.pathsep + (target / "demo-classpath.txt").read_text().strip()
            with (LOGS / (module + ".log")).open("w") as log:
                running[module] = subprocess.Popen(
                    ["java", "-Dspring.devtools.restart.enabled=false", "-Xmx300m", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1",
                     "-cp", cp, main, *options(module)], cwd=ROOT / module, env=env,
                    stdout=log, stderr=subprocess.STDOUT)
        deadline = time.monotonic() + 240
        base = url("api-gateway")
        for module, process in running.items():
            while True:
                if process.poll() is not None or time.monotonic() > deadline:
                    raise SystemExit(f"Check {LOGS}/{module}.log")
                try:
                    with socket.create_connection(("127.0.0.1", SERVICES[module][0]), timeout=1):
                        break
                except OSError:
                    time.sleep(1)
        with urlopen(base + "/api/v1/product/catalogue", timeout=15) as response:
            if b"SP662" not in response.read():
                raise SystemExit("Demo fixture missing")
        try:
            with urlopen(base + "/", timeout=10) as page:
                homepage = base + "/"
                html = page.read()
        except HTTPError as error:
            if error.code != 404:
                raise
            homepage = base + "/index.html"
            with urlopen(homepage, timeout=10) as page:
                html = page.read()
        if b"<ws-shop" not in html:
            raise SystemExit("Build the storefront before using --skip-build.")
        print(f"Wissal Store demo at {homepage}  |  Ctrl+C stops the services and discards data", flush=True)
        if check:
            subprocess.run([sys.executable, str(ROOT / "scripts/check-demo.py")], check=True)
        else:
            while all(p.poll() is None for p in running.values()):
                time.sleep(1)
            raise SystemExit(f"A service stopped. See {LOGS}")
    finally:
        for p in running.values():
            if p.poll() is None:
                p.terminate()
        for p in running.values():
            try:
                p.wait(timeout=10)
            except subprocess.TimeoutExpired:
                p.kill()
                p.wait()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--skip-build", action="store_true", help="Reuse compiled services and storefront")
    parser.add_argument("--check", action="store_true", help="Run smoke checks then exit")
    args = parser.parse_args()
    try:
        if not args.skip_build:
            build()
        serve(args.check)
    except KeyboardInterrupt:
        pass

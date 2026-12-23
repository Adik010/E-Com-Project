"""Run checkout integration tests on loopback. No provider accounts required."""
import argparse
import os
import shutil
import socket
import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[1]
SUITES = {
    "api-gateway": ["ApiGatewayApplicationTests"],
    "order-service": ["OrderServiceApplicationTests", "OrderWorkflowTest"],
    "payment-service": ["PaymentServiceApplicationTests", "PaymentTest", "OutboxRetryTest"],
    "notification-service": ["NotificationIntegrationTest", "NotificationConsumerTest"],
    "product-service": ["CatalogueRedisTest"],
}


@contextmanager
def disposable_redis(binary, work):
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    config = work / "redis.conf"
    config.write_text(f'bind 127.0.0.1\nport {port}\nprotected-mode yes\n'
                      'save ""\nappendonly no\nmaxmemory 64mb\n', encoding="ascii")
    server = subprocess.Popen([binary, config.name], cwd=work)
    try:
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline and server.poll() is None:
            try:
                with socket.create_connection(("127.0.0.1", port), timeout=1) as connection:
                    connection.sendall(b"INFO server\r\n")
                    info = connection.recv(8192)
                    if f"process_id:{server.pid}\r\n".encode() in info:
                        break
            except OSError:
                pass
            time.sleep(0.1)
        else:
            raise RuntimeError("Disposable Redis did not start")
        yield port
    finally:
        if server.poll() is None:
            server.terminate()
            try:
                server.wait(10)
            except subprocess.TimeoutExpired:
                server.kill()
                server.wait()


def test(maven, module, suites, env):
    print(f"Testing {module}", flush=True)
    args = [maven, "-B", "-ntp", "-Dtest=" + ",".join(suites),
            "-DargLine=-Xmx512m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1", "test"]
    subprocess.run(args, cwd=ROOT / module, env=env, check=True)
    reports = ROOT / module / "target" / "surefire-reports"
    total = 0
    for suite in suites:
        report, = reports.glob(f"TEST-*.{suite}.xml")
        result = ElementTree.parse(report).getroot()
        if not int(result.get("tests")) or any(int(result.get(k)) for k in ("skipped", "failures", "errors")):
            raise RuntimeError(f"Incomplete integration coverage for {suite}")
        total += int(result.get("tests"))
    return total


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--redis-server", default="redis-server", help="Path to the local Redis executable")
    args = parser.parse_args()
    redis = shutil.which(args.redis_server)
    mvn = shutil.which("mvn")
    if not redis or not mvn:
        parser.error("Redis and Maven executables are required")
    # Do not inherit the developer's application credentials or service endpoints.
    env = {k: v for k, v in os.environ.items()
           if not k.upper().startswith(("SPRING_", "STRIPE_", "TWILIO_", "KAFKA_", "CHECKOUT_",
                                        "REDIS_", "NOTIFICATION_", "EUREKA_", "AWS_", "MAIL_"))
           and k.upper() not in {"INTERNAL_KEY", "JWT_SECRET", "METRICS_PORT", "MIGRATE_EXISTING"}}
    env["MAVEN_OPTS"] = "-Xmx256m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
    with tempfile.TemporaryDirectory(prefix="checkout-") as directory:
        work = Path(directory)
        # On Debian, Redis selects server or RDB checker by the symlink name in argv[0].
        with disposable_redis(os.path.abspath(redis), work) as port:
            env.update(REDIS_TEST_PORT=str(port), CHECKOUT_EVENT_DIR=directory)
            count = 0
            for module, suites in SUITES.items():
                count += test(mvn, module, suites, env)
                if module == "payment-service":
                    # The next module must consume the bytes captured from the payment broker.
                    for name in ("paid.json", "expired.json"):
                        if not (work / name).stat().st_size:
                            raise RuntimeError(f"Missing Kafka record {name}")
            print(f"Passed {count} checkout integration and regression tests")


if __name__ == "__main__":
    main()

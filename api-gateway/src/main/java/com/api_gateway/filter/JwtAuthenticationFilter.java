package com.api_gateway.filter;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import org.jspecify.annotations.NonNull;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final String SECRET_KEY;

    public JwtAuthenticationFilter(@org.springframework.beans.factory.annotation.Value("${JWT_SECRET}") String secret) {
        if (secret == null || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32)
            throw new IllegalArgumentException("JWT_SECRET must contain at least 32 UTF-8 bytes");
        this.SECRET_KEY = secret;
    }


    // Open URL
    private static final List<String> openApiEndpoints = List.of(
            "/api/v1/auth/login",
            "/api/v1/auth/store_signup",
            "/api/v1/auth/customer_signup"
    );


    // Protect URL (which takes key-value pair)
    private static final Map<String, List<String>> protectedEndpointsWithRoles = Map.of(
            "/api/v1/product/add", List.of("ROLE_STORE")
    );


    @Override
    public Mono<Void> filter(ServerWebExchange exchange, @NonNull GatewayFilterChain chain) {
        String requestPath = exchange.getRequest().getURI().getPath();

        String method = exchange.getRequest().getMethod().name();
        String uuid = "[0-9a-fA-F-]{36}";
        boolean guestCart = ("POST".equals(method) && requestPath.equals("/api/v1/cart/add"))
                || ("GET".equals(method) && requestPath.matches("/api/v1/cart/" + uuid))
                || (("PATCH".equals(method) || "DELETE".equals(method)) && requestPath.matches("/api/v1/cart/" + uuid + "/items/[0-9]+"))
                || ("DELETE".equals(method) && requestPath.matches("/api/v1/cart/" + uuid + "/clear"));
        if (guestCart && exchange.getRequest().getHeaders().getFirst("Authorization") == null)
            return chain.filter(exchange);
        // Allow public endpoints
        if (isPublicEndpoint(requestPath) || (org.springframework.http.HttpMethod.GET.equals(exchange.getRequest().getMethod())
                && requestPath.matches("/api/v1/product/(list/categories|list/search|list/categories/[0-9]+/subcategories|catalogue|[0-9]+|[0-9]+/variants|variants/[0-9]+)"))) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        String token = authHeader.substring(7);

        try {
            DecodedJWT jwt = JWT.require(Algorithm.HMAC256(SECRET_KEY))
                    .build()
                    .verify(token);

            String role = jwt.getClaim("role").asString();

            System.out.println("Request path: " + requestPath);
            System.out.println("Role from token: " + role);

            if (!isAuthorized(requestPath, role)) {
                exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                return exchange.getResponse().setComplete();
            }

            // Pass role to downstream services (optional)
            exchange = exchange.mutate()
                    .request(r -> r.header("X-User-Role", role))
                    .build();

        } catch (JWTVerificationException e) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        return chain.filter(exchange);
    }

    private boolean isPublicEndpoint(String path) {
        return openApiEndpoints.stream().anyMatch(path::equalsIgnoreCase);
    }

    private boolean isAuthorized(String path, String role) {
        for (Map.Entry<String, List<String>> entry : protectedEndpointsWithRoles.entrySet()) {
            String protectedPath = entry.getKey();
            List<String> allowedRoles = entry.getValue();

            if (path.startsWith(protectedPath)) {
                System.out.println("Matched protected path: " + protectedPath + " | Allowed roles: " + allowedRoles);
                return allowedRoles.contains(role);
            }
        }
        return true; // Allow access if path is not protected (can be changed to false to deny by default)
    }

    @Override
    public int getOrder() {
        return -1;
    }
}

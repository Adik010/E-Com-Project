package com.product_service;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

@Component
@ConditionalOnProperty(name="catalogue.cache.enabled",havingValue="true")
@RequiredArgsConstructor
// Security and correlation filters must still execute on a cache hit.
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class CatalogueCache extends OncePerRequestFilter {
    private static final String GENERATION = "catalogue:generation";
    private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH", "DELETE");
    private final StringRedisTemplate redis;
    private volatile boolean invalidationPending;

    private void invalidate() {
        // A fresh namespace also prevents stale hits if Redis evicts just the generation key.
        redis.opsForValue().set(GENERATION, UUID.randomUUID().toString());
        invalidationPending = false;
    }

    private String generation() {
        if (invalidationPending) invalidate();
        var values = redis.opsForValue();
        var generation = values.get(GENERATION);
        if (generation == null) {
            values.setIfAbsent(GENERATION, UUID.randomUUID().toString());
            generation = values.get(GENERATION);
        }
        return generation;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (WRITES.contains(request.getMethod())) {
            chain.doFilter(request, response);
            if (response.getStatus()/100 == 2 && (path.startsWith("/internal/stock/")
                    || (path.startsWith("/api/v1/product/") && !path.startsWith("/api/v1/product/internal/")))) {
                try {
                    invalidate();
                } catch (DataAccessException unavailable) {
                    invalidationPending = true;
                    logger.warn("Catalogue invalidation will retry on the next read");
                }
            }
            return;
        }
        String accept = request.getHeader("Accept");
        if (!"GET".equals(request.getMethod()) || !path.matches("/api/v1/product/(catalogue|[0-9]+)")
                || request.getHeader("Authorization") != null || request.getHeader("Origin") != null
                || (accept != null && !"application/json".equals(accept) && !"*/*".equals(accept))) {
            chain.doFilter(request, response);
            return;
        }
        String key;
        String json;
        try {
            var generation = generation();
            key = generation == null ? null : "catalogue:" + generation + ":" + path + "?"
                    + java.util.Objects.toString(request.getQueryString(), "");
            json = key == null ? null : redis.opsForValue().get(key);
        } catch (DataAccessException unavailable) {
            chain.doFilter(request, response);
            return;
        }
        if (json != null) {
            response.setContentType("application/json");
            response.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
            return;
        }
        var buffer = new ContentCachingResponseWrapper(response);
        chain.doFilter(request, buffer);
        if (key != null && buffer.getStatus() == 200 && "application/json".equals(buffer.getContentType())) {
            try {
                redis.opsForValue().set(key, new String(buffer.getContentAsByteArray(), StandardCharsets.UTF_8),
                        Duration.ofSeconds(30));
            } catch (DataAccessException unavailable) {
                logger.warn("Catalogue cache write unavailable");
            }
        }
        buffer.copyBodyToResponse();
    }
}

package com.product_service;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.util.ContentCachingResponseWrapper;

@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="catalogue.cache.enabled",havingValue="true")
@lombok.RequiredArgsConstructor
public class CatalogueCache extends org.springframework.web.filter.OncePerRequestFilter {
    private final StringRedisTemplate redis;
    private static final String GENERATION="catalogue:generation";

    private String generation() {
        try { return java.util.Objects.toString(redis.opsForValue().get(GENERATION),"0"); }
        catch (org.springframework.dao.DataAccessException unavailable) { return null; }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException, IOException {
        String path=request.getRequestURI();
        if (!"GET".equals(request.getMethod())) {
            chain.doFilter(request,response);
            if (response.getStatus()/100==2 && (path.startsWith("/internal/stock/") || path.startsWith("/api/v1/product/"))) {
                try { redis.opsForValue().increment(GENERATION); }
                catch (org.springframework.dao.DataAccessException unavailable) {
                    logger.warn("Cache invalidation unavailable");
                }
            }
            return;
        }
        if (!path.matches("/api/v1/product/(catalogue|[0-9]+)") || request.getHeader("Authorization")!=null
                || request.getHeader("Origin")!=null) {
            chain.doFilter(request,response);
            return;
        }
        var generation=generation();
        if (generation==null) { chain.doFilter(request,response); return; }
        String key="catalogue:"+generation+":"+path+"?"+java.util.Objects.toString(request.getQueryString(),"");
        try {
            var json=redis.opsForValue().get(key);
            if (json!=null) {
                response.setContentType("application/json");
                response.getOutputStream().write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return;
            }
        } catch (org.springframework.dao.DataAccessException unavailable) {
            chain.doFilter(request,response);
            return;
        }
        var buffer=new ContentCachingResponseWrapper(response);
        chain.doFilter(request,buffer);
        if (buffer.getStatus()==200 && "application/json".equals(buffer.getContentType())) {
            try {
                redis.opsForValue().set(key,new String(buffer.getContentAsByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8),Duration.ofSeconds(30));
            } catch (org.springframework.dao.DataAccessException unavailable) { logger.warn("Cache write unavailable"); }
        }
        buffer.copyBodyToResponse();
    }
}

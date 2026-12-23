package com.api_gateway;

import com.github.benmanes.caffeine.cache.*;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.core.Ordered;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@org.springframework.stereotype.Component
public class RequestGuard implements GlobalFilter,Ordered {
    private final Cache<String,AtomicInteger> counts = Caffeine.newBuilder()
            .maximumSize(50000).expireAfterWrite(Duration.ofMinutes(1)).build();

    public int getOrder() { return -10; }
    public Mono<Void> filter(ServerWebExchange exchange,GatewayFilterChain chain) {
        String id=UUID.randomUUID().toString();
        exchange.getResponse().getHeaders().set("X-Correlation-ID",id);
        var remote=exchange.getRequest().getRemoteAddress();
        String ip=remote==null?"unknown":remote.getHostString();
        if (counts.get(ip,k->new AtomicInteger()).incrementAndGet()>120) {
            exchange.getResponse().setStatusCode(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);
            exchange.getResponse().getHeaders().set("Retry-After","60");
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange.mutate().request(r->r.headers(h->{
            h.remove("X-Service-Key");
            h.set("X-Correlation-ID",id);
        })).build());
    }
}

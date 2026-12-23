package com.product_service;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.context.annotation.Bean;
import jakarta.servlet.http.*;
import jakarta.servlet.*;
import java.io.IOException;

@RestControllerAdvice
public class RequestPolicy extends org.springframework.web.filter.OncePerRequestFilter {
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<RequestPolicy> requestPolicyRegistration() {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(this);
        registration.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }

    @Bean
    feign.Retryer readRetry() {
        return new feign.Retryer() {
            boolean attempted;
            public void continueOrPropagate(feign.RetryableException ex) {
                if (attempted || ex.request().httpMethod()!=feign.Request.HttpMethod.GET) throw ex;
                attempted=true;
            }
            public feign.Retryer clone() { return readRetry(); }
        };
    }

    @Bean
    feign.RequestInterceptor correlation() {
        return template -> {
            String id=org.slf4j.MDC.get("correlationId");
            if (id!=null) template.header("X-Correlation-ID",id);
        };
    }

    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws IOException,ServletException {
        String id=request.getHeader("X-Correlation-ID");
        if (id==null || !id.matches("[a-zA-Z0-9_-]{1,64}")) id=java.util.UUID.randomUUID().toString();
        response.setHeader("X-Correlation-ID",id);
        try (var ignored=org.slf4j.MDC.putCloseable("correlationId",id)) {
            chain.doFilter(request,response);
            logger.info(request.getMethod()+" "+response.getStatus());
        }
    }

    @ExceptionHandler({org.springframework.dao.DataIntegrityViolationException.class,
        org.springframework.dao.ConcurrencyFailureException.class})
    ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Concurrent or conflicting update");
    }

    @ExceptionHandler({feign.FeignException.class,org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException.class})
    ProblemDetail remote(RuntimeException error) {
        for (Throwable cause=error;cause!=null;cause=cause.getCause()) {
            if (cause instanceof feign.FeignException ex && ex.status()>=400 && ex.status()<500)
                return ProblemDetail.forStatus(ex.status());
        }
        return ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }
}

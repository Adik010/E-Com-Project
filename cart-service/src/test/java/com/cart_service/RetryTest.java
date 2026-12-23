package com.cart_service;

import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import feign.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RetryTest {
    interface Api {
        @RequestLine("GET /variants") String list();
        @RequestLine("POST /orders") String create();
    }
    @Test void onlyReadsRetry() {
        var server=new WireMockServer(options().dynamicPort());
        server.start();
        try {
            server.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(503).withHeader("Retry-After","0")));
            Api api=Feign.builder().retryer(new RequestPolicy().readRetry()).target(Api.class,server.baseUrl());
            assertThrows(FeignException.class,api::list);
            assertThrows(FeignException.class,api::create);
            server.verify(2,getRequestedFor(urlEqualTo("/variants")));
            server.verify(1,postRequestedFor(urlEqualTo("/orders")));
        } finally { server.stop(); }
    }
}

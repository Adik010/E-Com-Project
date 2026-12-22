package com.product_service.filter;
import com.product_service.feign.AuthServiceFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import jakarta.servlet.FilterChain;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtFilterTest {
    @Test void invalidTokenStopsRequest() throws Exception {
        var jwt = mock(JwtService.class);
        var auth = mock(AuthServiceFeignClient.class);
        var chain = mock(FilterChain.class);
        when(jwt.validateTokenAndRetrieveSubject("bad")).thenThrow(new com.auth0.jwt.exceptions.JWTVerificationException("invalid"));
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization","Bearer bad");
        var response = new MockHttpServletResponse();
        new JwtFilter(jwt,auth).doFilter(request,response,chain);
        assertEquals(401,response.getStatus());
        verifyNoInteractions(auth,chain);
    }
    @Test void missingUserStopsRequest() throws Exception {
        var jwt = mock(JwtService.class);
        var auth = mock(AuthServiceFeignClient.class);
        var chain = mock(FilterChain.class);
        when(jwt.validateTokenAndRetrieveSubject("valid")).thenReturn("customer");
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization","Bearer valid");
        var response = new MockHttpServletResponse();
        new JwtFilter(jwt,auth).doFilter(request,response,chain);
        assertEquals(401,response.getStatus());
        verifyNoInteractions(chain);
    }
}

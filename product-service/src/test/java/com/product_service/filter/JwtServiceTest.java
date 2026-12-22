package com.product_service.filter;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import org.junit.jupiter.api.Test;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private static final String SECRET = "test-only-secret-0123456789-abcdefgh";
    @Test void rejectsShortSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("short"));
    }
    @Test void acceptsValidToken() {
        String token = JWT.create().withSubject("customer").withExpiresAt(new Date(System.currentTimeMillis()+60000))
            .sign(Algorithm.HMAC256(SECRET));
        assertEquals("customer",new JwtService(SECRET).validateTokenAndRetrieveSubject(token));
    }
    @Test void rejectsDifferentSigningKey() {
        String token = JWT.create().withSubject("customer").sign(Algorithm.HMAC256(SECRET+"different"));
        assertThrows(JWTVerificationException.class, () -> new JwtService(SECRET).validateTokenAndRetrieveSubject(token));
    }
    @Test void rejectsExpiredToken() {
        String token = JWT.create().withSubject("customer").withExpiresAt(new Date(System.currentTimeMillis()-60000))
            .sign(Algorithm.HMAC256(SECRET));
        assertThrows(JWTVerificationException.class, () -> new JwtService(SECRET).validateTokenAndRetrieveSubject(token));
    }
}

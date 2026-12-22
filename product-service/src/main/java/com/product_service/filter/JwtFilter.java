package com.product_service.filter;


import com.product_service.dto.UserDto;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.product_service.feign.AuthServiceFeignClient;

import java.io.IOException;
import java.util.Collections;

@Component
public class JwtFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    private final AuthServiceFeignClient authServiceFeignClient;

    public JwtFilter(JwtService jwtService, AuthServiceFeignClient authServiceFeignClient) {
        this.jwtService = jwtService;
        this.authServiceFeignClient = authServiceFeignClient;
    }


    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String jwt = authHeader.substring(7);
            String username;
            try {
                username = jwtService.validateTokenAndRetrieveSubject(jwt);
                if (username == null || username.isBlank()) throw new IllegalArgumentException("Missing subject");
            } catch (com.auth0.jwt.exceptions.JWTVerificationException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                response.sendError(401, "Invalid bearer token");
                return;
            }

            UserDto user;
            try {
                user = authServiceFeignClient.getUserByUsername(username, authHeader);
            } catch (feign.FeignException ex) {
                SecurityContextHolder.clearContext();
                response.sendError(ex.status() == 401 || ex.status() == 403 || ex.status() == 404 ? 401 : 503);
                return;
            }
            if (user == null || user.getRole() == null || user.getRole().isBlank()) {
                SecurityContextHolder.clearContext();
                response.sendError(401);
                return;
            }



            var authToken = new UsernamePasswordAuthenticationToken(
                    user, null, Collections.singleton(new SimpleGrantedAuthority(user.getRole())));

            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
        }


        filterChain.doFilter(request, response);


    }
}

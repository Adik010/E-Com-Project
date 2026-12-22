package com.product_service.configuration;


import com.product_service.filter.JwtFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class ProductSecurityConfig {

    private final JwtFilter filter;

    public ProductSecurityConfig(JwtFilter filter) {
        this.filter = filter;
    }

    @Bean
    public SecurityFilterChain securityConfig(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(req -> {
                    req.requestMatchers("/internal/stock/**").permitAll()
                            .requestMatchers("/api/v1/product/admin/**").hasRole("STORE")
                            .requestMatchers("/api/v1/product/add").hasRole("STORE")
                            .requestMatchers(HttpMethod.POST, "/api/v1/product/*/variants").hasRole("STORE")
                            .requestMatchers("/api/v1/product/admin/**", "/api/v1/product/upload").hasRole("STORE")
                            .requestMatchers(HttpMethod.GET, "/api/v1/product/list/categories", "/api/v1/product/list/search",
                                    "/api/v1/product/list/categories/*/subcategories", "/api/v1/product/catalogue",
                                    "/api/v1/product/{productId:[0-9]+}", "/api/v1/product/{productId:[0-9]+}/variants",
                                    "/api/v1/product/variants/{variantId:[0-9]+}").permitAll()
                            .anyRequest()
                            .authenticated();
        }).httpBasic(Customizer.withDefaults())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();}}

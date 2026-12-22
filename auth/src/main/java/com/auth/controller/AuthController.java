package com.auth.controller;


import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import com.auth.dto.*;
import com.auth.entity.User;
import com.auth.repository.UserRepository;
import com.auth.service.AuthService;
import com.auth.service.JwtService;

@RestController
@RequestMapping("/api/v1/auth/")
public class AuthController {

    private final UserRepository userRepository;

    private final AuthService authService;

    private final JwtService jwtService;

    private final AuthenticationManager authManager;

    AuthController(UserRepository userRepository, AuthService authService, JwtService jwtService, AuthenticationManager authManager) {
        this.userRepository = userRepository;
        this.authService = authService;
        this.jwtService = jwtService;
        this.authManager = authManager;
    }

    @PostMapping("/store_signup")
    public ResponseEntity<APIResponseDto<String>> newStore(@RequestBody UserDto dto) {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Store accounts require controlled provisioning");
    }

    @PostMapping("/customer_signup")
    public ResponseEntity<APIResponseDto<String>> newCustomer(@RequestBody UserDto dto) {
        dto.setRole("ROLE_CUSTOMER");
        APIResponseDto<String> response = authService.register(dto);
        return new ResponseEntity<>(response, HttpStatusCode.valueOf(response.getStatus()));
    }


    @PostMapping("/login")
    public ResponseEntity<APIResponseDto<String>> loginCheck(@RequestBody LoginDto loginDto){

        APIResponseDto<String> response = new APIResponseDto<>();

        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken(loginDto.getUsername(), loginDto.getPassword());

        try {
            Authentication authenticate = authManager.authenticate(token);

            if(authenticate.isAuthenticated()) {
                String jwtToken = jwtService.generateToken(loginDto.getUsername(),
                        authenticate.getAuthorities().iterator().next().getAuthority());

                response.setMessage("Login Successful");
                response.setStatus(200);
                response.setData(jwtToken);  // return JWT
                return new ResponseEntity<>(response, HttpStatusCode.valueOf(response.getStatus()));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        response.setMessage("Failed");
        response.setStatus(401);
        response.setData("Un-Authorized Access");
        return new ResponseEntity<>(response, HttpStatusCode.valueOf(response.getStatus()));
    }

    public record UserView(String username, String role) {}
    @GetMapping("/get-user")
    public UserView getUserByUsername(@RequestParam String username, Authentication authentication) {
        if (authentication == null || !username.equals(authentication.getName()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        User user = userRepository.findByUsername(username);
        if (user == null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        return new UserView(user.getUsername(), user.getRole());
    }

}

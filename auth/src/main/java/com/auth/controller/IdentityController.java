package com.auth.controller;
import com.auth.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/auth")
public class IdentityController {
    private final UserRepository users;
    public IdentityController(UserRepository users) { this.users = users; }
    public record Identity(Long id, String role, String email) {}
    @GetMapping("/me")
    public Identity me(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var user = users.findByUsername(auth.getName());
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new Identity((long) user.getId(), user.getRole(), user.getEmail());
    }
}

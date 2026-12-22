package com.auth.controller;

import com.auth.dto.UserDto;
import com.auth.entity.User;
import com.auth.repository.UserRepository;
import com.auth.service.AuthService;
import com.auth.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthControllerSecurityTest {
    private final UserRepository users = mock(UserRepository.class);
    private final AuthService auth = mock(AuthService.class);
    private final AuthController controller = new AuthController(users,auth,mock(JwtService.class),mock(AuthenticationManager.class));
    @Test void storeSelfRegistrationForbidden() {
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.newStore(new UserDto())).getStatusCode().value());
        verifyNoInteractions(auth);
    }
    @Test void foreignIdentityForbidden() {
        Authentication principal=mock(Authentication.class);
        when(principal.getName()).thenReturn("alice");
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.getUserByUsername("bob",principal)).getStatusCode().value());
        verifyNoInteractions(users);
    }
    @Test void identityResponseContainsOnlyUsernameAndRole() {
        Authentication principal=mock(Authentication.class);
        when(principal.getName()).thenReturn("alice");
        User user=mock(User.class);
        when(user.getUsername()).thenReturn("alice");
        when(user.getRole()).thenReturn("ROLE_CUSTOMER");
        when(users.findByUsername("alice")).thenReturn(user);
        var result=controller.getUserByUsername("alice",principal);
        assertEquals("alice",result.username());
        assertEquals("ROLE_CUSTOMER",result.role());
        assertEquals(2,result.getClass().getRecordComponents().length);
        verify(user,never()).getPassword();
    }
}

package com.authapp.security;

import com.authapp.security.jwt.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil jwtUtil;
    private UserDetails testUser;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        // Set fields via reflection (normally injected by Spring)
        ReflectionTestUtils.setField(jwtUtil, "secret",
                "dGhpcy1pcy1hLXZlcnktbG9uZy1zZWNyZXQta2V5LWZvci1qd3QtdG9rZW4tZ2VuZXJhdGlvbi1wbGVhc2UtY2hhbmdlLWluLXByb2R1Y3Rpb24");
        ReflectionTestUtils.setField(jwtUtil, "accessTokenExpiration", 1800000L);
        ReflectionTestUtils.setField(jwtUtil, "refreshTokenExpiration", 604800000L);

        testUser = new User(
                "test@example.com",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    void generateAccessToken_shouldReturnNonNullToken() {
        String token = jwtUtil.generateAccessToken(testUser);
        assertNotNull(token);
        assertFalse(token.isEmpty());
    }

    @Test
    void extractUsername_shouldReturnCorrectEmail() {
        String token = jwtUtil.generateAccessToken(testUser);
        String username = jwtUtil.extractUsername(token);
        assertEquals("test@example.com", username);
    }

    @Test
    void extractRoles_shouldReturnUserRoles() {
        String token = jwtUtil.generateAccessToken(testUser);
        List<String> roles = jwtUtil.extractRoles(token);
        assertEquals(1, roles.size());
        assertEquals("ROLE_USER", roles.get(0));
    }

    @Test
    void validateToken_shouldReturnTrueForValidToken() {
        String token = jwtUtil.generateAccessToken(testUser);
        assertTrue(jwtUtil.validateToken(token, testUser));
    }

    @Test
    void validateToken_shouldReturnFalseForDifferentUser() {
        String token = jwtUtil.generateAccessToken(testUser);
        UserDetails otherUser = new User("other@example.com", "password",
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        assertFalse(jwtUtil.validateToken(token, otherUser));
    }

    @Test
    void isTokenExpired_shouldReturnFalseForFreshToken() {
        String token = jwtUtil.generateAccessToken(testUser);
        assertFalse(jwtUtil.isTokenExpired(token));
    }
}

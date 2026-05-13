package com.authapp.controller;

import com.authapp.dto.request.LoginRequest;
import com.authapp.dto.request.RefreshTokenRequest;
import com.authapp.dto.request.RegisterRequest;
import com.authapp.dto.response.LoginResponse;
import com.authapp.dto.response.MessageResponse;
import com.authapp.dto.response.RefreshTokenResponse;
import com.authapp.entity.RefreshToken;
import com.authapp.exception.TokenRefreshException;
import com.authapp.security.jwt.JwtUtil;
import com.authapp.service.AuthService;
import com.authapp.service.RefreshTokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final JwtUtil jwtUtil;

    @PostMapping("/register")
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshTokenResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        String token = request.getRefreshToken();

        return refreshTokenService.findByToken(token)
                .map(refreshTokenService::verifyExpiration)
                .map(RefreshToken::getUser)
                .map(user -> {
                    String newAccessToken = jwtUtil.generateAccessToken(
                            new org.springframework.security.core.userdetails.User(
                                    user.getEmail(),
                                    user.getPassword(),
                                    user.getRoles().stream()
                                            .map(role -> new SimpleGrantedAuthority(role.getName().name()))
                                            .collect(Collectors.toList())
                            )
                    );
                    return ResponseEntity.ok(new RefreshTokenResponse(newAccessToken));
                })
                .orElseThrow(() -> new TokenRefreshException("Refresh token not found!"));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(@RequestHeader("Authorization") String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.badRequest().body(new MessageResponse("Invalid Authorization header"));
        }
        String jwt = authHeader.substring(7);
        authService.logout(jwt);
        return ResponseEntity.ok(new MessageResponse("Logged out successfully!"));
    }
}

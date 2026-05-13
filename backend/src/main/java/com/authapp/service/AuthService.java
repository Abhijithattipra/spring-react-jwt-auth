package com.authapp.service;

import com.authapp.dto.request.LoginRequest;
import com.authapp.dto.request.RegisterRequest;
import com.authapp.dto.response.LoginResponse;
import com.authapp.dto.response.UserResponse;
import com.authapp.entity.RefreshToken;
import com.authapp.entity.Role;
import com.authapp.entity.RoleType;
import com.authapp.entity.User;
import com.authapp.exception.UserAlreadyExistsException;
import com.authapp.repository.RoleRepository;
import com.authapp.repository.UserRepository;
import com.authapp.security.jwt.JwtUtil;
import com.authapp.util.PasswordValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService tokenBlacklistService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MINUTES = 30;

    @Transactional
    public void register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new UserAlreadyExistsException("Email already registered!");
        }

        PasswordValidator.validate(request.getPassword());

        User user = new User();
        user.setEmail(request.getEmail());
        user.setName(request.getName());
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        Role userRole = roleRepository.findByName(RoleType.ROLE_USER)
                .orElseThrow(() -> new RuntimeException("Default role ROLE_USER not found. Run init.sql first."));
        user.setRoles(Set.of(userRole));

        userRepository.save(user);
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        // Check if account is locked and unlock if lock duration has passed
        userRepository.findByEmail(request.getEmail()).ifPresent(user -> {
            if (!user.isAccountNonLocked() && user.getLockTime() != null) {
                if (user.getLockTime().plusMinutes(LOCK_DURATION_MINUTES).isBefore(LocalDateTime.now())) {
                    user.setAccountNonLocked(true);
                    user.setFailedLoginAttempts(0);
                    user.setLockTime(null);
                    userRepository.save(user);
                }
            }
        });

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail(),
                            request.getPassword()
                    )
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();

            User user = userRepository.findByEmail(request.getEmail())
                    .orElseThrow(() -> new UsernameNotFoundException("User not found"));

            // Reset failed attempts on successful login
            user.setFailedLoginAttempts(0);
            user.setLockTime(null);
            userRepository.save(user);

            String accessToken = jwtUtil.generateAccessToken(userDetails);
            RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getId());

            UserResponse userResponse = new UserResponse(
                    user.getId(),
                    user.getEmail(),
                    user.getName(),
                    user.getRoles().stream()
                            .map(role -> role.getName().name())
                            .collect(Collectors.toSet()),
                    user.getCreatedAt()
            );

            return new LoginResponse(accessToken, refreshToken.getToken(), userResponse);

        } catch (BadCredentialsException e) {
            handleFailedLogin(request.getEmail());
            throw new BadCredentialsException("Invalid email or password");
        }
    }

    private void handleFailedLogin(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);

            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setAccountNonLocked(false);
                user.setLockTime(LocalDateTime.now());
            }

            userRepository.save(user);
        });
    }

    public void logout(String accessToken) {
        tokenBlacklistService.blacklistToken(accessToken);

        String email = jwtUtil.extractUsername(accessToken);
        userRepository.findByEmail(email).ifPresent(user ->
                refreshTokenService.deleteByUserId(user.getId())
        );
    }
}

package com.authapp.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${jwt.access-token-expiration}")
    private long accessTokenExpiration;

    private static final String BLACKLIST_PREFIX = "blacklist:";

    /**
     * Add a JWT access token to the blacklist.
     * The entry auto-expires when the token would have expired anyway.
     */
    public void blacklistToken(String token) {
        String key = BLACKLIST_PREFIX + token;
        long ttlSeconds = accessTokenExpiration / 1000;
        redisTemplate.opsForValue().set(key, "blacklisted", ttlSeconds, TimeUnit.SECONDS);
    }

    /**
     * Check whether a token has been blacklisted (user logged out).
     */
    public boolean isBlacklisted(String token) {
        String key = BLACKLIST_PREFIX + token;
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }
}

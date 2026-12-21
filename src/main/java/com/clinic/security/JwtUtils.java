package com.clinic.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;

@Component
public class JwtUtils {
    static final String LOCAL_DEV_SECRET = "local-dev-only-change-me-32chars-min";
    private static final Logger log = LoggerFactory.getLogger(JwtUtils.class);

    private final Environment environment;

    @Value("${clinic.jwt.secret}")
    private String secret;

    @Value("${clinic.jwt.expire-hours:12}")
    private long expireHours;

    public JwtUtils(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    void validateSecret() {
        if (!StringUtils.hasText(secret)
                || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET 必须通过环境变量提供，且不少于 32 字节");
        }
        if (LOCAL_DEV_SECRET.equals(secret) && !usingOnlyLocalProfile()) {
            String[] activeProfiles = environment.getActiveProfiles();
            String profiles = activeProfiles.length == 0
                    ? "未显式启用（default）"
                    : String.join(",", activeProfiles);
            log.warn("""
                    ============================================================
                    [SECURITY WARNING] 正在使用本地开发默认 JWT_SECRET
                    当前不是显式 local profile：{}
                    生产环境必须注入 JWT_SECRET 环境变量，禁止使用开发默认值上线。
                    ============================================================
                    """, profiles);
        }
    }

    private boolean usingOnlyLocalProfile() {
        String[] activeProfiles = environment.getActiveProfiles();
        return activeProfiles.length > 0
                && Arrays.stream(activeProfiles)
                .allMatch(profile -> "local".equalsIgnoreCase(profile));
    }

    private SecretKey key() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(Long userId, String username, String roleCode) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", roleCode)
                .issuedAt(new Date(now))
                .expiration(new Date(now + expireHours * 3600_000L))
                .signWith(key())
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}

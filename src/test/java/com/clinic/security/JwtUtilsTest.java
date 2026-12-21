package com.clinic.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class JwtUtilsTest {

    @Test
    void noActiveProfileWithDevelopmentDefaultPrintsSecurityWarning(CapturedOutput output) {
        JwtUtils jwt = jwtWithSecret(new MockEnvironment(), JwtUtils.LOCAL_DEV_SECRET);

        assertDoesNotThrow(jwt::validateSecret);
        String token = jwt.createToken(7L, "doctor1", "doctor");
        assertEquals("7", jwt.parse(token).getSubject());
        assertTrue(output.getAll().contains("SECURITY WARNING"));
        assertTrue(output.getAll().contains("当前不是显式 local profile：未显式启用（default）"));
        assertTrue(output.getAll().contains("生产环境必须注入 JWT_SECRET"));
    }

    @Test
    void explicitLocalProfileWithDevelopmentDefaultDoesNotPrintSecurityWarning(CapturedOutput output) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        JwtUtils jwt = jwtWithSecret(environment, JwtUtils.LOCAL_DEV_SECRET);

        assertDoesNotThrow(jwt::validateSecret);
        assertFalse(output.getAll().contains("SECURITY WARNING"));
    }

    @Test
    void nonLocalProfileWithDevelopmentDefaultPrintsSecurityWarning(CapturedOutput output) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        JwtUtils jwt = jwtWithSecret(environment, JwtUtils.LOCAL_DEV_SECRET);

        assertDoesNotThrow(jwt::validateSecret);
        assertTrue(output.getAll().contains("当前不是显式 local profile：prod"));
        assertTrue(output.getAll().contains("生产环境必须注入 JWT_SECRET"));
    }

    @Test
    void injectedSecretOverridesDefaultThroughSpringPropertyBinding() {
        String injectedSecret = "injected-production-secret-32-bytes-minimum";
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            TestPropertyValues.of(
                    "clinic.jwt.secret=" + injectedSecret,
                    "clinic.jwt.expire-hours=12"
            ).applyTo(context);
            context.register(JwtUtils.class);
            context.refresh();

            JwtUtils injected = context.getBean(JwtUtils.class);
            String token = injected.createToken(9L, "13900000002", "patient");
            JwtUtils developmentDefault = jwtWithSecret(
                    new MockEnvironment(), JwtUtils.LOCAL_DEV_SECRET);

            assertEquals("9", injected.parse(token).getSubject());
            assertThrows(JwtException.class, () -> developmentDefault.parse(token));
        }
    }

    @Test
    void shortInjectedSecretIsRejected() {
        JwtUtils jwt = jwtWithSecret(new MockEnvironment(), "too-short");

        IllegalStateException exception = assertThrows(
                IllegalStateException.class, jwt::validateSecret);
        assertTrue(exception.getMessage().contains("不少于 32 字节"));
    }

    private JwtUtils jwtWithSecret(MockEnvironment environment, String secret) {
        JwtUtils jwt = new JwtUtils(environment);
        ReflectionTestUtils.setField(jwt, "secret", secret);
        ReflectionTestUtils.setField(jwt, "expireHours", 12L);
        return jwt;
    }
}

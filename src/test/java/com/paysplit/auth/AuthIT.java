package com.paysplit.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.support.IntegrationTest;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class AuthIT extends IntegrationTest {
    @Autowired JwtEncoder encoder;

    @Test
    void registerLoginMeRefreshLogout() throws Exception {
        TestUser u = registerUser(false);
        String me = getJson("/api/v1/users/me", u.token(), 200);
        assertThat(me).contains(u.email()).contains("PENDING").doesNotContain("password");

        String rotated = postJson("/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + u.refreshToken() + "\"}", 200);
        String newRefresh = read(rotated, "$.refreshToken");
        assertThat(newRefresh).isNotEqualTo(u.refreshToken());
        getJson("/api/v1/users/me", read(rotated, "$.accessToken"), 200);

        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/logout"), null,
                "{\"refreshToken\":\"" + newRefresh + "\"}", 204);
        postJson("/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + newRefresh + "\"}", 401);
    }

    @Test
    void reusingARotatedRefreshTokenRevokesTheWholeFamily() throws Exception {
        TestUser u = registerUser(false);
        String r1 = postJson("/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + u.refreshToken() + "\"}", 200);
        String second = read(r1, "$.refreshToken");
        // attacker replays the first (already used) token
        assertThat(postJson("/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + u.refreshToken() + "\"}", 401))
                .contains("INVALID_REFRESH_TOKEN");
        // the legitimate newer token is now dead too
        postJson("/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + second + "\"}", 401);
        Integer reuse = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action='REFRESH_TOKEN_REUSE_DETECTED' "
                + "AND actor_user_id = ?", Integer.class, u.id());
        assertThat(reuse).isEqualTo(1);
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameGenericError() throws Exception {
        TestUser u = registerUser(false);
        String a = postJson("/api/v1/auth/login", null, "{\"email\":\"" + u.email() + "\",\"password\":\"Wrong12345\"}", 401);
        String b = postJson("/api/v1/auth/login", null, "{\"email\":\"nobody@example.com\",\"password\":\"Wrong12345\"}", 401);
        assertThat((String) read(a, "$.detail")).isEqualTo(read(b, "$.detail")).isEqualTo("Invalid email or password");
    }

    @Test
    void validationAndDuplicateEmail() throws Exception {
        String bad = postJson("/api/v1/auth/register", null, "{\"firstName\":\"\",\"lastName\":\"x\",\"email\":\"not-an-email\",\"password\":\"short\"}", 400);
        assertThat(bad).contains("VALIDATION_FAILED").contains("email").contains("password");
        TestUser u = registerUser(false);
        postJson("/api/v1/auth/register", null, "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\""
                + u.email().toUpperCase() + "\",\"password\":\"Password123\"}", 409);
    }

    @Test
    void expiredAndForgedTokensAreRefused() throws Exception {
        TestUser u = registerUser(false);
        var now = java.time.Instant.now();
        String expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject(u.id().toString()).issuedAt(now.minus(Duration.ofHours(2)))
                        .expiresAt(now.minus(Duration.ofHours(1))).claim("roles", java.util.List.of("USER")).build())).getTokenValue();
        getJson("/api/v1/users/me", expired, 401);
        getJson("/api/v1/users/me", u.token().substring(0, u.token().length() - 3) + "abc", 401);
        getJson("/api/v1/users/me", "garbage", 401);
    }

    @Test
    void usersCannotUseAdminOrSandboxEndpoints() throws Exception {
        TestUser u = registerUser(false);
        getJson("/api/v1/admin/users", u.token(), 403);
        patchJson("/api/v1/admin/users/" + u.id() + "/verification", u.token(), "{\"status\":\"VERIFIED\"}", 403);
        submitIncomeAs(u.token(), u, 403);
        getJson("/api/v1/admin/users", adminToken(), 200);
    }

    @Test
    void profileUpdateIgnoresFieldsUsersMayNotChange() throws Exception {
        TestUser u = registerUser(false);
        String r = patchJson("/api/v1/users/me", u.token(), "{\"firstName\":\"Bola\",\"role\":\"ADMIN\",\"verificationStatus\":\"VERIFIED\"}", 200);
        assertThat(r).contains("Bola").contains("\"role\":\"USER\"").contains("PENDING");
    }

    @Test
    void loginIsRateLimited() throws Exception {
        rateLimiter.reset();
        // test profile allows 1000/min; exhaust a separate small bucket by calling the limiter directly
        for (int i = 0; i < 1000; i++) rateLimiter.check("login:127.0.0.1");
        postJson("/api/v1/auth/login", null, "{\"email\":\"a@b.com\",\"password\":\"x\"}", 429);
        rateLimiter.reset();
    }

    private void submitIncomeAs(String token, TestUser u, int status) throws Exception {
        postJson("/api/v1/sandbox/income-events", token, "{\"virtualAccountNumber\":\"" + u.virtualAccount()
                + "\",\"amount\":\"1000\",\"currency\":\"NGN\",\"source\":\"X\",\"externalReference\":\"" + newRef() + "\"}", status);
    }
}

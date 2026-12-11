package dev.bhavya.orders.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Signs real tokens locally and checks every way a token should be rejected. */
class TokenValidationTest {

    private static final String ISSUER = "http://localhost:9000";
    private static final String AUDIENCE = "orders-api";

    private final KeyPair trustedKey = newKey();
    private final KeyPair otherKey = newKey();
    private final JwtDecoder decoder = SecurityConfig.withValidation(
            NimbusJwtDecoder.withPublicKey((RSAPublicKey) trustedKey.getPublic()).build(), ISSUER, AUDIENCE);

    @Test
    void acceptsValidToken() {
        Jwt jwt = decoder.decode(sign(trustedKey, claims().build()));
        assertThat(jwt.getSubject()).isEqualTo("orders-service");
    }

    @Test
    void rejectsExpiredToken() {
        Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
        String token = sign(trustedKey, claims().issuedAt(past).expiresAt(past.plus(10, ChronoUnit.MINUTES)).build());
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsWrongAudience() {
        String token = sign(trustedKey, claims().audience(List.of("billing-api")).build());
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsWrongIssuer() {
        String token = sign(trustedKey, claims().issuer("https://evil.example.com").build());
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsTokenSignedByUnknownKey() {
        String token = sign(otherKey, claims().build());
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(BadJwtException.class);
    }

    private static JwtClaimsSet.Builder claims() {
        Instant now = Instant.now();
        return JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject("orders-service")
                .audience(List.of(AUDIENCE))
                .issuedAt(now)
                .expiresAt(now.plus(10, ChronoUnit.MINUTES))
                .claim("scope", "orders.read");
    }

    private static String sign(KeyPair key, JwtClaimsSet claims) {
        RSAKey rsa = new RSAKey.Builder((RSAPublicKey) key.getPublic())
                .privateKey((RSAPrivateKey) key.getPrivate())
                .keyID("test-key")
                .build();
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsa)));
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static KeyPair newKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

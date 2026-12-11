package dev.bhavya.orders.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthoritiesConverterTest {

    private final JwtAuthoritiesConverter converter = new JwtAuthoritiesConverter();

    private static Jwt.Builder baseJwt() {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("alice")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600));
    }

    @Test
    void mapsScopesAndRoles() {
        Jwt jwt = baseJwt()
                .claim("scope", "orders.read orders.write")
                .claim("roles", List.of("ADMIN", "USER"))
                .build();

        List<String> names = converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();

        assertThat(names).contains("SCOPE_orders.read", "SCOPE_orders.write", "ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void handlesScopeAsAList() {
        Jwt jwt = baseJwt().claim("scope", List.of("orders.read")).build();

        List<String> names = converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();

        assertThat(names).containsExactly("SCOPE_orders.read");
    }

    @Test
    void tokenWithoutRolesClaimCarriesNoRoles() {
        Jwt jwt = baseJwt().claim("scope", "orders.read").build();

        List<String> names = converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();

        assertThat(names).containsExactly("SCOPE_orders.read");
    }
}

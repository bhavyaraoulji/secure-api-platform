package dev.bhavya.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TokenEndpointTest {

    @Autowired MockMvc mvc;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired ObjectMapper objectMapper;

    @Test
    void issuesAccessTokenForClientCredentials() throws Exception {
        mvc.perform(post("/oauth2/token")
                        .with(httpBasic("orders-service", "orders-secret"))
                        .param("grant_type", "client_credentials")
                        .param("scope", "orders.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.token_type").value("Bearer"));
    }

    @Test
    void tokenCarriesAudienceScopeAndRoles() throws Exception {
        String body = mvc.perform(post("/oauth2/token")
                        .with(httpBasic("orders-service", "orders-secret"))
                        .param("grant_type", "client_credentials")
                        .param("scope", "orders.read orders.write"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(body).get("access_token").asText();
        Jwt jwt = jwtDecoder.decode(token);

        assertThat(jwt.getAudience()).containsExactly("orders-api");
        assertThat(jwt.getClaimAsStringList("scope")).containsExactlyInAnyOrder("orders.read", "orders.write");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("SERVICE");
        assertThat(jwt.getHeaders().get("alg")).isEqualTo("RS256");
    }

    @Test
    void rejectsWrongClientSecret() throws Exception {
        mvc.perform(post("/oauth2/token")
                        .with(httpBasic("orders-service", "not-the-secret"))
                        .param("grant_type", "client_credentials"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsScopeTheClientDoesNotHave() throws Exception {
        mvc.perform(post("/oauth2/token")
                        .with(httpBasic("orders-service", "orders-secret"))
                        .param("grant_type", "client_credentials")
                        .param("scope", "orders.admin"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_scope"));
    }

    @Test
    void publishesOidcDiscoveryAndJwks() throws Exception {
        mvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("http://localhost:9000"))
                .andExpect(jsonPath("$.jwks_uri").value("http://localhost:9000/oauth2/jwks"));

        mvc.perform(get("/oauth2/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"));
    }
}

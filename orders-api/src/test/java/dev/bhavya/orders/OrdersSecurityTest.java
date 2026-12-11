package dev.bhavya.orders;

import dev.bhavya.orders.security.JwtAuthoritiesConverter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OrdersSecurityTest {

    @Autowired MockMvc mvc;

    private static final String NEW_ORDER = "{\"item\":\"router\",\"quantity\":2}";

    private static JwtRequestPostProcessor token(String scope, String... roles) {
        return jwt()
                .jwt(j -> j.subject("alice").claim("scope", scope).claim("roles", List.of(roles)))
                .authorities(new JwtAuthoritiesConverter());
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/orders")).andExpect(status().isUnauthorized());
    }

    @Test
    void readScopeCanListOrders() throws Exception {
        mvc.perform(get("/orders").with(token("orders.read"))).andExpect(status().isOk());
    }

    @Test
    void readScopeCannotCreateOrders() throws Exception {
        mvc.perform(post("/orders").with(token("orders.read"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_ORDER))
                .andExpect(status().isForbidden());
    }

    @Test
    void writeScopeCreatesOrderTaggedWithCaller() throws Exception {
        mvc.perform(post("/orders").with(token("orders.write"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_ORDER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.item").value("router"))
                .andExpect(jsonPath("$.createdBy").value("alice"));
    }

    @Test
    void invalidOrderBodyIsRejected() throws Exception {
        mvc.perform(post("/orders").with(token("orders.write"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"item\":\"\",\"quantity\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteNeedsAdminRole() throws Exception {
        mvc.perform(delete("/orders/1").with(token("orders.read orders.write", "USER")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/orders/999").with(token("orders.read", "ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unlistedPathsAreDeniedEvenWithAToken() throws Exception {
        mvc.perform(get("/internal/config").with(token("orders.read orders.write", "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}

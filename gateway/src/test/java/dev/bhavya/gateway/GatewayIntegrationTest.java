package dev.bhavya.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(
        properties = {
                "ORDERS_API_URL=http://127.0.0.1:1",  // nothing listens here; we only check what the gateway does
                "gateway.rate-limit.requests=2"
        })
@AutoConfigureWebTestClient
class GatewayIntegrationTest {

    @Autowired WebTestClient client;

    @Test
    void requestWithoutTokenNeverReachesBackend() {
        client.get().uri("/api/orders").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void callerOverTheLimitGets429() {
        WebTestClient carol = client.mutateWith(mockJwt().jwt(j -> j.subject("carol")));

        for (int i = 0; i < 2; i++) {
            int status = carol.get().uri("/api/orders").exchange().returnResult(Void.class).getStatus().value();
            assertThat(status).isNotIn(401, 429);
        }

        carol.get().uri("/api/orders").exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                .expectHeader().valueEquals("Retry-After", "60");
    }

    @Test
    void healthIsPublic() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }
}

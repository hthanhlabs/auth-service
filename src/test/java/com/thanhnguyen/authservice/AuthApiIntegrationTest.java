package com.thanhnguyen.authservice;

import com.thanhnguyen.authservice.service.RevokedTokenCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Map;

@SpringBootTest(properties = {
        // ghi đè cấu hình H2 của profile test
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
        "spring.flyway.locations=classpath:db/migration"
})
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AuthApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private ApplicationContext context;

    @MockitoBean
    private RevokedTokenCacheService revokedTokenCacheService;

    @Test
    void registerLoginLogoutFlow() {
        WebTestClient client = WebTestClient.bindToApplicationContext(context).build();
        Map<String, String> account = Map.of(
                "username", "itest01", "email", "itest01@example.com", "password", "Passw0rd!123");

        post(client, "/api/auth/register", account).expectStatus().isCreated();
        post(client, "/api/auth/register", account).expectStatus().isEqualTo(409);

        Map<?, ?> body = post(client, "/api/auth/login",
                Map.of("identifier", "itest01", "password", "Passw0rd!123"))
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        Object refreshToken = ((Map<?, ?>) body.get("data")).get("refreshToken");

        post(client, "/api/auth/logout", Map.of("refreshToken", refreshToken))
                .expectStatus().isOk();
        post(client, "/api/auth/refresh", Map.of("refreshToken", refreshToken))
                .expectStatus().isUnauthorized();
    }

    private WebTestClient.ResponseSpec post(WebTestClient client, String uri, Object body) {
        return client.post().uri(uri).bodyValue(body).exchange();
    }
}

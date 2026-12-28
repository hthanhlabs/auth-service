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


import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.Map;
import java.util.concurrent.*;
import java.util.stream.IntStream;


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

    @Test
    void assignRoleRequiresAdminHeader() {
        WebTestClient client = WebTestClient.bindToApplicationContext(context).build();
        Map<String, String> account = Map.of(
                "username", "rtest01", "email", "rtest01@example.com", "password", "Passw0rd!123");

        Map<?, ?> registerBody = post(client, "/api/auth/register", account)
                .expectStatus().isCreated()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        String userId = (String) ((Map<?, ?>) registerBody.get("data")).get("id");

        // Khong co header X-User-Roles -> 403
        client.post()
                .uri("/api/auth/users/" + userId + "/roles")
                .bodyValue(Map.of("role", "ROLE_REVIEWER"))
                .exchange()
                .expectStatus().isForbidden();

        // Header co nhung khong phai ROLE_ADMIN -> 403
        client.post()
                .uri("/api/auth/users/" + userId + "/roles")
                .header("X-User-Roles", "ROLE_USER")
                .bodyValue(Map.of("role", "ROLE_REVIEWER"))
                .exchange()
                .expectStatus().isForbidden();

        // Header co ROLE_ADMIN -> 200, role duoc gan
        Map<?, ?> assignBody = client.post()
                .uri("/api/auth/users/" + userId + "/roles")
                .header("X-User-Roles", "ROLE_ADMIN")
                .bodyValue(Map.of("role", "ROLE_REVIEWER"))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();

        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) ((Map<?, ?>) assignBody.get("data")).get("roles");
        assertThat(roles).containsExactlyInAnyOrder("ROLE_USER", "ROLE_REVIEWER");
    }

    @Test
    void removeRoleCannotRemoveBaseRoleViaApi() {
        WebTestClient client = WebTestClient.bindToApplicationContext(context).build();
        Map<String, String> account = Map.of(
                "username", "rtest02", "email", "rtest02@example.com", "password", "Passw0rd!123");

        Map<?, ?> registerBody = post(client, "/api/auth/register", account)
                .expectStatus().isCreated()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        String userId = (String) ((Map<?, ?>) registerBody.get("data")).get("id");

        client.delete()
                .uri("/api/auth/users/" + userId + "/roles/ROLE_USER")
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(409);
    }


    @Test
    void concurrentRefreshWithSameTokenOnlyOneSucceeds() throws Exception {
        WebTestClient client = WebTestClient.bindToApplicationContext(context).build();
        Map<String, String> account = Map.of(
                "username", "racetest01", "email", "racetest01@example.com", "password", "Passw0rd!123");

        post(client, "/api/auth/register", account).expectStatus().isCreated();

        Map<?, ?> loginBody = post(client, "/api/auth/login",
                Map.of("identifier", "racetest01", "password", "Passw0rd!123"))
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult()
                .getResponseBody();
        Object refreshToken = ((Map<?, ?>) loginBody.get("data")).get("refreshToken");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<Integer>> futures = IntStream.range(0, 2)
                .mapToObj(i -> pool.<Integer>submit(() -> {
                    ready.countDown();
                    go.await();
                    return post(client, "/api/auth/refresh", Map.of("refreshToken", refreshToken))
                            .returnResult(Map.class)
                            .getStatus()
                            .value();
                }))
                .toList();

        ready.await();
        go.countDown();

        long successCount = futures.stream()
                .map(f -> {
                    try {
                        return f.get(10, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .filter(status -> status == 200)
                .count();

        pool.shutdown();
        assertThat(successCount).isEqualTo(1);
    }

    private WebTestClient.ResponseSpec post(WebTestClient client, String uri, Object body) {
        return client.post().uri(uri).bodyValue(body).exchange();
    }
}

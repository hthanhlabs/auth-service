package com.thanhnguyen.authservice.web;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.thanhnguyen.authservice.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CorrelationIdTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void correlationIdIsReturnedAndLogged() {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing(); // chụp MDC ngay trên thread ghi log
                super.append(event);
            }
        };
        appender.start();
        logger.addAppender(appender);

        try {
            WebTestClient.bindToApplicationContext(context).build()
                    .post().uri("/api/auth/login")
                    .header("X-Correlation-Id", "test-correlation-0001")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("identifier", "nobody", "password", "wrong-password"))
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectHeader().valueEquals("X-Correlation-Id", "test-correlation-0001");

            assertThat(appender.list).anySatisfy(event ->
                    assertThat(event.getMDCPropertyMap())
                            .containsEntry("correlationId", "test-correlation-0001"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}

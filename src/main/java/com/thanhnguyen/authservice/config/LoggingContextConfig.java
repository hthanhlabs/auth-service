package com.thanhnguyen.authservice.config;

import com.thanhnguyen.authservice.web.CorrelationIdFilter;
import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;

@Configuration
public class LoggingContextConfig {

    static {
        String key = CorrelationIdFilter.MDC_KEY;
        ContextRegistry.getInstance().<String>registerThreadLocalAccessor(
                key,
                () -> MDC.get(key),
                value -> MDC.put(key, value),
                () -> MDC.remove(key));
        Hooks.enableAutomaticContextPropagation();
    }
}

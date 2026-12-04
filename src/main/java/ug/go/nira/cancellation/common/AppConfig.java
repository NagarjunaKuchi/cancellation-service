package ug.go.nira.cancellation.common;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.context.annotation.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class AppConfig {
    @Bean Clock clock() { return Clock.systemUTC(); }

    /** Correlation id from the caller (X-Correlation-Id) or generated; echoed in the response and written to logs and events. */
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<OncePerRequestFilter> correlationFilter() {
        var filter = new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
                String id = req.getHeader("X-Correlation-Id");
                if (id == null || !id.matches("[A-Za-z0-9\\-]{8,64}")) id = UUID.randomUUID().toString();
                MDC.put("correlationId", id);
                res.setHeader("X-Correlation-Id", id);
                try { chain.doFilter(req, res); } finally { MDC.remove("correlationId"); }
            }
        };
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<OncePerRequestFilter>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);      // before Spring Security so 401/403 responses carry the id too
        return registration;
    }
}

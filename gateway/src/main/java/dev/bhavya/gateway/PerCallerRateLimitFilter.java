package dev.bhavya.gateway;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window rate limit per caller (the token's subject). Over the limit returns 429.
 * Kept in memory so the project runs without Redis; with more than one gateway
 * instance this would move to a shared store.
 */
@Component
public class PerCallerRateLimitFilter implements GlobalFilter, Ordered {

    private record Window(long startMillis, int count) {}

    private final int limit;
    private final long windowMillis;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Autowired
    public PerCallerRateLimitFilter(@Value("${gateway.rate-limit.requests:20}") int limit,
                                    @Value("${gateway.rate-limit.window-seconds:60}") long windowSeconds) {
        this(limit, windowSeconds, Clock.systemUTC());
    }

    PerCallerRateLimitFilter(int limit, long windowSeconds, Clock clock) {
        this.limit = limit;
        this.windowMillis = windowSeconds * 1000;
        this.clock = clock;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .map(Principal::getName)
                .defaultIfEmpty("anonymous")
                .flatMap(caller -> {
                    if (tryAcquire(caller)) {
                        return chain.filter(exchange);
                    }
                    exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                    exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(windowMillis / 1000));
                    return exchange.getResponse().setComplete();
                });
    }

    boolean tryAcquire(String caller) {
        long now = clock.millis();
        Window updated = windows.compute(caller, (key, current) -> {
            if (current == null || now - current.startMillis() >= windowMillis) {
                return new Window(now, 1);
            }
            return new Window(current.startMillis(), current.count() + 1);
        });
        return updated.count() <= limit;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}

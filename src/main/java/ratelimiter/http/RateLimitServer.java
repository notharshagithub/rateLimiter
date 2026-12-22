package ratelimiter.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;
import ratelimiter.core.RateLimiter;
import ratelimiter.factory.RateLimiterFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;

/**
 * Small HTTP service that puts a limiter in front of {@code GET /api}, keyed by the
 * {@code X-Api-Key} header, and answers 429 with {@code Retry-After} when exhausted.
 */
public final class RateLimitServer {

    private RateLimitServer() {}

    public static HttpServer start(int port, RateLimiter limiter) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api", exchange -> handle(exchange, limiter));
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        return server;
    }

    private static void handle(HttpExchange exchange, RateLimiter limiter) throws IOException {
        String key = exchange.getRequestHeaders().getFirst("X-Api-Key");
        if (key == null || key.isBlank()) {
            respond(exchange, 401, "missing X-Api-Key");
            return;
        }
        RateLimitResult result = limiter.tryAcquire(key);
        exchange.getResponseHeaders().set("X-RateLimit-Remaining", Long.toString(result.getRemainingQuota()));
        if (result.isAllowed()) {
            respond(exchange, 200, "ok");
        } else {
            long seconds = Math.max(1, (result.getRetryAfterMillis() + 999) / 1000);
            exchange.getResponseHeaders().set("Retry-After", Long.toString(seconds));
            respond(exchange, 429, "rate limit exceeded");
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /** Args: [port] [algorithm] [limit] [windowSeconds] */
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        var algorithm = RateLimiterFactory.Algorithm.valueOf(args.length > 1 ? args[1] : "TOKEN_BUCKET");
        long limit = args.length > 2 ? Long.parseLong(args[2]) : 5;
        long seconds = args.length > 3 ? Long.parseLong(args[3]) : 60;
        start(port, RateLimiterFactory.create(algorithm,
                RateLimitConfig.of(limit, Duration.ofSeconds(seconds))));
        System.out.println("Listening on http://localhost:" + port + "/api using " + algorithm);
    }
}

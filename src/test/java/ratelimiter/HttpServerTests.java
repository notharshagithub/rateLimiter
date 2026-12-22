package ratelimiter;

import ratelimiter.algorithms.FixedWindowRateLimiter;
import ratelimiter.http.RateLimitServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static ratelimiter.TestRunner.equal;
import static ratelimiter.TestRunner.test;

final class HttpServerTests {

    static void run() {
        test("HTTP server returns 401, 200 then 429 with Retry-After", () -> {
            var server = RateLimitServer.start(0,
                    new FixedWindowRateLimiter(RateLimiterTests.config(1, 30_000), new ManualClock()));
            try {
                var client = HttpClient.newHttpClient();
                var uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/api");
                var anonymous = HttpRequest.newBuilder(uri).build();
                var keyed = HttpRequest.newBuilder(uri).header("X-Api-Key", "abc").build();
                equal(401, client.send(anonymous, HttpResponse.BodyHandlers.ofString()).statusCode());
                equal(200, client.send(keyed, HttpResponse.BodyHandlers.ofString()).statusCode());
                var denied = client.send(keyed, HttpResponse.BodyHandlers.ofString());
                equal(429, denied.statusCode());
                equal("30", denied.headers().firstValue("Retry-After").orElse(null));
            } finally {
                server.stop(0);
                ((java.util.concurrent.ExecutorService) server.getExecutor()).shutdown();
            }
        });
    }
}

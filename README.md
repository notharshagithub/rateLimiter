# Rate Limiter

![CI](https://github.com/notharshagithub/rateLimiter/actions/workflows/ci.yml/badge.svg) ![Java](https://img.shields.io/badge/Java-17+-ED8B00) ![dependencies](https://img.shields.io/badge/dependencies-none-brightgreen)

A thread-safe rate limiting library in plain Java (no dependencies) with five
interchangeable algorithms and a small HTTP server that returns `429` with
`Retry-After`. It was designed around one requirement: **only calls to a paid
external resource consume quota**, not every incoming request.

**Contents:** [Request path](#request-path) · [Algorithms](#algorithms) · [Design decisions](#design-decisions) · [Run it](#run-it) · [Benchmark](#benchmark) · [Project layout](#project-layout) · [Limitations](#limitations) · [Next steps](#next-steps)

## Request path

```mermaid
flowchart LR
    C[Client request] --> S[DataEnrichmentService]
    S -->|cache hit or local work| R[Response, no quota used]
    S -->|external call needed| G[ExternalResourceGateway]
    G --> P[RateLimiterRegistry: policy + tenant]
    P --> L{RateLimiter.tryAcquire}
    L -->|allowed| X[External API]
    L -->|denied| D[Degraded response]
```

## Algorithms

| Algorithm | Memory per key | Behaviour | Trade-off |
|---|---|---|---|
| Fixed window | O(1) | Counter reset every window | Up to 2x the limit around a boundary |
| Sliding window log | O(limit) | Exact over any rolling window | Memory grows with the limit |
| Sliding window counter | O(1) | Weighs the previous window | Approximate; assumes even spread |
| Token bucket | O(1) | Bursts up to capacity, steady refill | Burst can reach the external API |
| Leaky bucket (GCRA) | O(1) | Same admission pattern as a token bucket, stored as one timestamp | Meters requests; does not queue them |

## Design decisions

- **One atomic decision.** `tryAcquire` checks, consumes and reports inside
  `ConcurrentHashMap.compute`, so there is no gap between check and update and no
  global lock.
- **Injected clock.** Time-based tests are exact and never sleep. The default
  clock is monotonic, so changing the system time does not reset limits.
- **Bounded memory.** `evictIdle()` removes keys whose state equals a fresh one.
  The caller decides how often to run it.
- **Strategy and factory.** Switching algorithms is a one-line configuration change.

See the [class diagram](docs/class-diagram.md).

## Run it

Requires JDK 17 or newer.

```bash
./build.sh test      # compile with -Werror and run the tests
./build.sh demo      # walk through the gateway flow
./build.sh serve     # HTTP server on :8080, token bucket, 5 requests per 60 s
./build.sh bench     # compare algorithm throughput
```

```bash
./build.sh serve 8080 SLIDING_WINDOW 3 10      # port, algorithm, limit, window seconds
curl -i -H 'X-Api-Key: demo' http://localhost:8080/api
```

## Benchmark

4,000,000 `tryAcquire` calls from 8 threads over 1,000 keys, limit 100 per second,
on an Intel i7-10610U with JDK 21:

| Algorithm | Million decisions per second |
|---|---|
| Leaky bucket | 14.6 |
| Token bucket | 13.2 |
| Fixed window | 12.9 |
| Sliding window log | 11.2 |
| Sliding window counter | 10.5 |

This is a single in-process run with a warm-up pass, not a JMH benchmark, and most
calls are denials at this limit. Treat it as a relative comparison.

## Project layout

```text
src/main/java/ratelimiter/
  core/        interface, config, result
  algorithms/  the five limiters
  factory/ registry/ gateway/ service/   how an application uses them
  http/        example server returning 429
  bench/ demo/ benchmark and walkthrough
src/test/java/  tests and test runner
```

## Limitations

- State lives in one JVM. Limits are not shared between instances; that needs a
  shared store (for example Redis with an atomic script).
- State is lost on restart.
- The HTTP server is an example, without TLS or authentication of the API key.

## Next steps

- Shared limits across instances with Redis and an atomic script
- JMH benchmarks
- Scheduled eviction of idle keys
- Maven or Gradle packaging with JUnit

## License

[MIT](LICENSE)

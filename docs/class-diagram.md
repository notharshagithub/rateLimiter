# Class diagram

```mermaid
classDiagram
  class RateLimiter {
    <<interface>>
    +tryAcquire(key) RateLimitResult
    +isAllowed(key) boolean
    +remainingQuota(key) long
    +algorithmName() String
  }
  class KeyedRateLimiter {
    <<abstract>>
    +evictIdle() int
    +trackedKeys() int
  }
  RateLimiter <|.. KeyedRateLimiter
  KeyedRateLimiter <|-- FixedWindowRateLimiter
  KeyedRateLimiter <|-- SlidingWindowRateLimiter
  KeyedRateLimiter <|-- SlidingWindowCounterRateLimiter
  KeyedRateLimiter <|-- TokenBucketRateLimiter
  KeyedRateLimiter <|-- LeakyBucketRateLimiter
  RateLimiterFactory ..> RateLimiter : creates
  RateLimiterRegistry o-- RateLimiter : one per policy
  ExternalResourceGateway --> RateLimiterRegistry
  ExternalResourceGateway --> ExternalClient
  DataEnrichmentService --> ExternalResourceGateway
  RateLimitServer --> RateLimiter
```

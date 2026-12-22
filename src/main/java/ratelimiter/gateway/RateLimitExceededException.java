package ratelimiter.gateway;

/** Thrown when a call to an external resource is refused by its rate limit policy. */
public class RateLimitExceededException extends Exception {
    private static final long serialVersionUID = 1L;

    public RateLimitExceededException(String message) {
        super(message);
    }
}

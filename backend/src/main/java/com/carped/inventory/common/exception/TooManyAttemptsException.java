package com.carped.inventory.common.exception;

public class TooManyAttemptsException extends RuntimeException {
    private final long retryAfterSeconds;
    public TooManyAttemptsException(long retryAfterSeconds) { super("Demasiados intentos fallidos. Intente de nuevo más tarde."); this.retryAfterSeconds = retryAfterSeconds; }
    public long getRetryAfterSeconds() { return retryAfterSeconds; }
}

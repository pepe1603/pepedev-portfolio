package dev.pepe1603.api.exception;

import org.springframework.security.authentication.BadCredentialsException;

/** Credenciales inválidas, con los intentos que quedan antes de que el rate limit bloquee. */
public class LoginFailedException extends BadCredentialsException {

    private final long remainingAttempts;

    public LoginFailedException(String message, long remainingAttempts, Throwable cause) {
        super(message, cause);
        this.remainingAttempts = remainingAttempts;
    }

    public long getRemainingAttempts() {
        return remainingAttempts;
    }
}

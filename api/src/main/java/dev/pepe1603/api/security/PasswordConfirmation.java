package dev.pepe1603.api.security;

import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.exception.LoginRateLimitedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Comprueba la contraseña actual en operaciones sensibles del panel. Usa el limitador del login, y el
 * error es 400 y no 401: el panel interpreta cualquier 401 como "la sesión caducó".
 */
@Component
public class PasswordConfirmation {

    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;

    public PasswordConfirmation(PasswordEncoder passwordEncoder, LoginRateLimiter loginRateLimiter) {
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
    }

    public void require(User user, String password, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        if (loginRateLimiter.isBlocked(ip, user.getEmail())) {
            throw new LoginRateLimitedException(loginRateLimiter.retryAfterSeconds(ip, user.getEmail()));
        }
        if (password == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            loginRateLimiter.recordFailure(ip, user.getEmail());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es correcta");
        }
        loginRateLimiter.onSuccess(ip, user.getEmail());
    }
}

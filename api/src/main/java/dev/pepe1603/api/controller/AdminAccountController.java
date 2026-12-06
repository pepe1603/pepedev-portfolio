package dev.pepe1603.api.controller;

import dev.pepe1603.api.dto.admin.EmailChangeConfirm;
import dev.pepe1603.api.dto.admin.EmailChangeRequest;
import dev.pepe1603.api.dto.admin.PasswordChangeRequest;
import dev.pepe1603.api.dto.auth.OtpChallengeResponse;
import dev.pepe1603.api.dto.common.ApiProblemDetail;
import dev.pepe1603.api.entity.AuthSession;
import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.enums.AuditAction;
import dev.pepe1603.api.enums.AuditResource;
import dev.pepe1603.api.exception.LoginRateLimitedException;
import dev.pepe1603.api.repository.AuthSessionRepository;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.AccessTokenReader;
import dev.pepe1603.api.security.LoginRateLimiter;
import dev.pepe1603.api.security.TokenBlacklist;
import dev.pepe1603.api.service.AuditService;
import dev.pepe1603.api.service.MailService;
import dev.pepe1603.api.service.OtpService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cambio de email y de contraseña del admin desde el panel.
 *
 * <p>{@code APP_ADMIN_EMAIL} y {@code APP_ADMIN_SECRET} solo siembran el usuario si la tabla está
 * vacía ({@code AdminBootstrap}); después, tocar el {@code .env} no cambia nada. Estos endpoints son
 * la forma de cambiarlos con la API en marcha.
 *
 * <p>Todos exigen la contraseña actual (un access token robado no debe poder quedarse con la
 * cuenta) y la comprueban con el mismo limitador que el login. Los errores no usan 401: el panel lo
 * interpreta como "la sesión caducó" y abriría el modal de sesión caducada.
 */
@RestController
@RequestMapping("/admin/account")
public class AdminAccountController {

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final AccessTokenReader accessTokenReader;
    private final TokenBlacklist tokenBlacklist;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;
    private final OtpService otpService;
    private final MailService mailService;
    private final AuditService auditService;

    public AdminAccountController(UserRepository userRepository, AuthSessionRepository authSessionRepository,
            AccessTokenReader accessTokenReader, TokenBlacklist tokenBlacklist, PasswordEncoder passwordEncoder,
            LoginRateLimiter loginRateLimiter, OtpService otpService, MailService mailService,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.authSessionRepository = authSessionRepository;
        this.accessTokenReader = accessTokenReader;
        this.tokenBlacklist = tokenBlacklist;
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
        this.otpService = otpService;
        this.mailService = mailService;
        this.auditService = auditService;
    }

    @PatchMapping("/password")
    @Transactional
    @Operation(summary = "Cambiar la contraseña del admin",
            description = "Exige la contraseña actual. Cierra todas las demás sesiones y mantiene la actual.")
    @ApiResponse(responseCode = "204", description = "Contraseña cambiada")
    @ApiResponse(responseCode = "400", description = "Contraseña actual incorrecta, o la nueva igual a la actual",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "Demasiados intentos con la contraseña actual",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    public ResponseEntity<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request,
            HttpServletRequest servletRequest) {
        User user = requireUser(servletRequest);
        requireCurrentPassword(user, request.currentPassword(), servletRequest);
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La contraseña nueva debe ser distinta de la actual");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        String currentSid = currentSid(servletRequest);
        List<AuthSession> active =
                authSessionRepository.findAllByUserIdAndRevokedAtIsNullOrderByLastSeenAtDesc(user.getId());
        for (AuthSession session : active) {
            if (!session.getSessionId().toString().equals(currentSid)) {
                revokeSession(session);
            }
        }
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "password-changed");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/email/request")
    @Operation(summary = "Pedir el cambio de email del admin",
            description = "Exige la contraseña actual y manda un código al email NUEVO. El email no cambia "
                    + "hasta confirmarlo con /admin/account/email/confirm, así no se puede fijar una dirección "
                    + "que no se controla (el login, la recuperación y el 2FA van a ese email).")
    @ApiResponse(responseCode = "202", description = "Código enviado al email nuevo",
            content = @Content(schema = @Schema(implementation = OtpChallengeResponse.class)))
    @ApiResponse(responseCode = "400", description = "Contraseña actual incorrecta, o el email es el mismo",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Email ya en uso, o el servidor no puede enviar correo",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "Demasiados intentos con la contraseña actual",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    public ResponseEntity<OtpChallengeResponse> requestEmailChange(@Valid @RequestBody EmailChangeRequest request,
            HttpServletRequest servletRequest) {
        User user = requireUser(servletRequest);
        requireCurrentPassword(user, request.currentPassword(), servletRequest);
        if (!mailService.canSend()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El servidor no puede enviar correo, así que no se puede verificar el email nuevo");
        }
        String newEmail = request.newEmail().strip();
        if (newEmail.equalsIgnoreCase(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ese ya es tu email");
        }
        if (userRepository.findByEmail(newEmail).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese email ya está en uso");
        }
        String challengeId = otpService.createChallenge(newEmail, servletRequest.getLocale());
        return ResponseEntity.accepted().body(new OtpChallengeResponse(challengeId));
    }

    @PostMapping("/email/confirm")
    @Transactional
    @Operation(summary = "Confirmar el cambio de email del admin",
            description = "Valida el código enviado al email nuevo y lo aplica. Como el token de acceso "
                    + "lleva el email, se cierran TODAS las sesiones, también la actual: hay que volver a entrar.")
    @ApiResponse(responseCode = "204", description = "Email cambiado; todas las sesiones cerradas")
    @ApiResponse(responseCode = "400", description = "Código incorrecto o caducado",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "El email ya está en uso",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    public ResponseEntity<Void> confirmEmailChange(@Valid @RequestBody EmailChangeConfirm request,
            HttpServletRequest servletRequest) {
        User user = requireUser(servletRequest);
        String newEmail = otpService.consume(request.challengeId(), request.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Código incorrecto o caducado"));
        if (newEmail.equalsIgnoreCase(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ese ya es tu email");
        }
        if (userRepository.findByEmail(newEmail).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese email ya está en uso");
        }

        String oldEmail = user.getEmail();
        user.setEmail(newEmail);
        // Sube token_version e invalida todas las sesiones: el subject de los tokens es el email.
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        for (AuthSession session : authSessionRepository
                .findAllByUserIdAndRevokedAtIsNullOrderByLastSeenAtDesc(user.getId())) {
            revokeSession(session);
        }
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "email-changed");
        notifyOldEmail(oldEmail, newEmail);
        return ResponseEntity.noContent().build();
    }

    /** Aviso al email anterior: si el cambio no lo hizo su dueño, es la única pista que tendrá. */
    private void notifyOldEmail(String oldEmail, String newEmail) {
        String plain = "El email de acceso de tu panel ha cambiado a " + newEmail + ". Si no has sido tú, "
                + "restablece la contraseña y revisa el acceso a tu cuenta.";
        mailService.sendAsync(oldEmail, "El email de tu cuenta ha cambiado", plain, "<p>" + plain + "</p>");
    }

    private void requireCurrentPassword(User user, String password, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        if (loginRateLimiter.isBlocked(ip, user.getEmail())) {
            throw new LoginRateLimitedException(loginRateLimiter.retryAfterSeconds(ip, user.getEmail()));
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            loginRateLimiter.recordFailure(ip, user.getEmail());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es correcta");
        }
        loginRateLimiter.onSuccess(ip, user.getEmail());
    }

    private void revokeSession(AuthSession session) {
        session.setRevokedAt(Instant.now());
        authSessionRepository.save(session);
        long remainingMillis = Duration.between(Instant.now(), session.getExpiresAt()).toMillis();
        if (remainingMillis > 0) {
            tokenBlacklist.revoke(session.getRefreshJti(), Duration.ofMillis(remainingMillis));
        }
    }

    private String currentSid(HttpServletRequest request) {
        return accessTokenReader.read(request).map(claims -> claims.get("sid", String.class)).orElse(null);
    }

    private User requireUser(HttpServletRequest request) {
        return accessTokenReader.read(request)
                .map(Claims::getSubject)
                .flatMap(userRepository::findByEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}

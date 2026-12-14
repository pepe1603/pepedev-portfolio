package dev.pepe1603.api.controller;

import dev.pepe1603.api.dto.admin.PasswordOnlyRequest;
import dev.pepe1603.api.dto.admin.TotpCodeRequest;
import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.enums.AuditAction;
import dev.pepe1603.api.enums.AuditResource;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.AccessTokenReader;
import dev.pepe1603.api.security.PasswordConfirmation;
import dev.pepe1603.api.service.AuditService;
import dev.pepe1603.api.service.TotpService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Segundo factor TOTP del admin (app autenticadora + códigos de recuperación). Alta en dos pasos
 * ({@code setup} y {@code enable}); con TOTP activo, el login lo pide en lugar del OTP por email. Las
 * acciones sensibles exigen la contraseña actual, con errores 400/429 y nunca 401.
 */
@RestController
@RequestMapping("/admin/totp")
public class AdminTotpController {

    private static final String ISSUER = "pepe1603-dev.com";

    private final UserRepository userRepository;
    private final AccessTokenReader accessTokenReader;
    private final PasswordConfirmation passwordConfirmation;
    private final TotpService totpService;
    private final AuditService auditService;

    public AdminTotpController(UserRepository userRepository, AccessTokenReader accessTokenReader,
            PasswordConfirmation passwordConfirmation, TotpService totpService, AuditService auditService) {
        this.userRepository = userRepository;
        this.accessTokenReader = accessTokenReader;
        this.passwordConfirmation = passwordConfirmation;
        this.totpService = totpService;
        this.auditService = auditService;
    }

    public record TotpStatus(boolean enabled, int recoveryCodesLeft) {
    }

    public record TotpSetup(String secret, String otpauthUri) {
    }

    public record RecoveryCodes(List<String> codes) {
    }

    @GetMapping
    @Operation(summary = "Estado del segundo factor TOTP")
    public TotpStatus status(HttpServletRequest request) {
        User user = requireUser(request);
        return new TotpStatus(Boolean.TRUE.equals(user.getTotpEnabled()), totpService.recoveryCodesLeft(user));
    }

    @PostMapping("/setup")
    @Operation(summary = "Empezar el alta del TOTP",
            description = "Exige la contraseña actual. Genera un secreto nuevo y lo deja pendiente: no se activa "
                    + "hasta confirmarlo con /enable. Repetirlo descarta el secreto pendiente anterior.")
    public TotpSetup setup(@Valid @RequestBody PasswordOnlyRequest body, HttpServletRequest request) {
        User user = requireUser(request);
        if (Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El TOTP ya está activo; desactívalo antes");
        }
        passwordConfirmation.require(user, body.currentPassword(), request);
        String secret = totpService.startSetup(user);
        String label = URLEncoder.encode(ISSUER + ":" + user.getEmail(), StandardCharsets.UTF_8).replace("+", "%20");
        return new TotpSetup(secret, "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + ISSUER
                + "&algorithm=SHA1&digits=6&period=30");
    }

    @PostMapping("/enable")
    @Operation(summary = "Activar el TOTP con un código de la app",
            description = "Devuelve los códigos de recuperación UNA sola vez. Si hay OTP por email activo, queda "
                    + "sustituido por el TOTP en el login.")
    public RecoveryCodes enable(@Valid @RequestBody TotpCodeRequest body, HttpServletRequest request) {
        User user = requireUser(request);
        List<String> codes = totpService.confirmSetup(user, body.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Código incorrecto. Comprueba la hora del móvil y vuelve a intentarlo"));
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "totp-enabled:true");
        return new RecoveryCodes(codes);
    }

    @PostMapping("/recovery-codes")
    @Operation(summary = "Generar códigos de recuperación nuevos",
            description = "Exige la contraseña actual. Los anteriores dejan de valer.")
    public RecoveryCodes regenerate(@Valid @RequestBody PasswordOnlyRequest body, HttpServletRequest request) {
        User user = requireActive(request);
        passwordConfirmation.require(user, body.currentPassword(), request);
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "totp-recovery-regenerated");
        return new RecoveryCodes(totpService.newRecoveryCodes(user));
    }

    @PostMapping("/disable")
    @Operation(summary = "Desactivar el TOTP", description = "Exige la contraseña actual.")
    public ResponseEntity<Void> disable(@Valid @RequestBody PasswordOnlyRequest body, HttpServletRequest request) {
        User user = requireUser(request);
        passwordConfirmation.require(user, body.currentPassword(), request);
        totpService.disable(user);
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "totp-enabled:false");
        return ResponseEntity.noContent().build();
    }

    private User requireActive(HttpServletRequest request) {
        User user = requireUser(request);
        if (!Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El TOTP no está activo");
        }
        return user;
    }

    private User requireUser(HttpServletRequest request) {
        return accessTokenReader.read(request)
                .map(claims -> claims.getSubject())
                .flatMap(userRepository::findByEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}

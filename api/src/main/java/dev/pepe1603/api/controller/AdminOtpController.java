package dev.pepe1603.api.controller;

import dev.pepe1603.api.dto.admin.OtpEnabledRequest;
import dev.pepe1603.api.dto.admin.OtpEnabledResponse;
import dev.pepe1603.api.dto.common.ApiProblemDetail;
import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.enums.AuditAction;
import dev.pepe1603.api.enums.AuditResource;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.AccessTokenReader;
import dev.pepe1603.api.security.OtpProperties;
import dev.pepe1603.api.security.PasswordConfirmation;
import dev.pepe1603.api.service.AuditService;
import dev.pepe1603.api.service.MailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/admin/otp")
public class AdminOtpController {

    private final UserRepository userRepository;
    private final AuditService auditService;
    private final AccessTokenReader accessTokenReader;
    private final OtpProperties otpProperties;
    private final MailService mailService;
    private final PasswordConfirmation passwordConfirmation;

    public AdminOtpController(UserRepository userRepository, AuditService auditService,
            AccessTokenReader accessTokenReader, OtpProperties otpProperties, MailService mailService,
            PasswordConfirmation passwordConfirmation) {
        this.otpProperties = otpProperties;
        this.mailService = mailService;
        this.passwordConfirmation = passwordConfirmation;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.accessTokenReader = accessTokenReader;
    }

    @GetMapping
    @Operation(summary = "Estado del segundo factor por email (OTP)",
            description = "Devuelve la preferencia guardada del usuario del token. Ojo: es su "
                    + "preferencia, no el feature flag APP_AUTH_OTP_ENABLED, que decide si el flujo "
                    + "OTP está disponible en el servidor.")
    @ApiResponse(responseCode = "200", description = "{ \"enabled\": boolean, \"available\": boolean }")
    @ApiResponse(responseCode = "401", description = "No autenticado",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    public OtpEnabledResponse getEnabled(HttpServletRequest servletRequest) {
        return new OtpEnabledResponse(Boolean.TRUE.equals(requireUser(servletRequest).getOtpEnabled()),
                otpAvailable());
    }

    @PatchMapping
    @Operation(summary = "Activar o desactivar el segundo factor por email (OTP)",
            description = "Activar exige el feature flag APP_AUTH_OTP_ENABLED y un remitente de correo "
                    + "configurado (409 si no, para no dejar al admin fuera). Desactivar exige "
                    + "currentPassword. Con el OTP activo, /auth/login responde 202 y exige /auth/login/verify.")
    @ApiResponse(responseCode = "204", description = "Preferencia actualizada")
    @ApiResponse(responseCode = "401", description = "Sin sesión",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "Demasiados intentos con la contraseña",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "El servidor no puede enviar códigos",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Cuerpo inválido o currentPassword incorrecta al desactivar",
            content = @Content(schema = @Schema(implementation = ApiProblemDetail.class)))
    public ResponseEntity<Void> setEnabled(@Valid @RequestBody OtpEnabledRequest request,
            HttpServletRequest servletRequest) {
        User user = requireUser(servletRequest);
        if (request.enabled()) {
            if (!otpAvailable()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El servidor no puede enviar códigos (flag OTP apagado o sin remitente de correo)");
            }
        } else if (Boolean.TRUE.equals(user.getOtpEnabled())) {
            passwordConfirmation.require(user, request.currentPassword(), servletRequest);
        }
        user.setOtpEnabled(request.enabled());
        userRepository.save(user);
        auditService.record(AuditAction.UPDATE, AuditResource.USER, user.getId(), "otp-enabled:" + request.enabled());
        return ResponseEntity.noContent().build();
    }

    private boolean otpAvailable() {
        return otpProperties.isEnabled() && mailService.canSend();
    }

    /** Usuario del Bearer; sin token válido o sin fila, 401. */
    private User requireUser(HttpServletRequest servletRequest) {
        return accessTokenReader.read(servletRequest)
                .map(claims -> claims.getSubject())
                .flatMap(userRepository::findByEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
    }
}
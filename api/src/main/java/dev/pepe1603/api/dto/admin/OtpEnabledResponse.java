package dev.pepe1603.api.dto.admin;

/** available: el servidor puede enviar códigos (flag global activo y remitente configurado). */
public record OtpEnabledResponse(boolean enabled, boolean available) {
}

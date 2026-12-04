package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.NotNull;

/** currentPassword solo se exige al desactivar: un access token robado no debe poder apagar el 2FA. */
public record OtpEnabledRequest(
        @NotNull(message = "El campo enabled es obligatorio")
        Boolean enabled,
        String currentPassword) {
}

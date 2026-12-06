package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.NotBlank;

/** Segundo paso del cambio de email: el challenge recibido y el código llegado al email nuevo. */
public record EmailChangeConfirm(
        @NotBlank(message = "El challengeId es obligatorio")
        String challengeId,
        @NotBlank(message = "El código es obligatorio")
        String code) {
}

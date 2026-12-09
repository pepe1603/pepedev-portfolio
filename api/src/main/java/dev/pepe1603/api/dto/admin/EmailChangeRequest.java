package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Primer paso del cambio de email: la contraseña actual y la dirección nueva, que recibirá un código. */
public record EmailChangeRequest(
        @NotBlank(message = "La contraseña actual es obligatoria")
        String currentPassword,
        @NotBlank(message = "El email nuevo es obligatorio")
        @Email(message = "Email inválido")
        @Size(max = 320, message = "El email no puede superar 320 caracteres")
        String newEmail) {
}

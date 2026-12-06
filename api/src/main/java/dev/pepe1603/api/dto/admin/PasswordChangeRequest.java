package dev.pepe1603.api.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cambio de contraseña desde el panel. El máximo de 72 caracteres es el límite real de bcrypt: más
 * allá la contraseña se truncaría en silencio y dos contraseñas distintas valdrían lo mismo.
 */
public record PasswordChangeRequest(
        @NotBlank(message = "La contraseña actual es obligatoria")
        String currentPassword,
        @NotBlank(message = "La contraseña nueva es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña nueva debe tener entre 8 y 72 caracteres")
        String newPassword) {
}

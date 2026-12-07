package dev.pepe1603.api.dto.auth;

/** {@code method}: "email" (código enviado al correo) o "totp" (app autenticadora o código de recuperación). */
public record OtpChallengeResponse(
        String challengeId,
        String method) {

    public OtpChallengeResponse(String challengeId) {
        this(challengeId, "email");
    }
}

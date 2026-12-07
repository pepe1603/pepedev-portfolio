package dev.pepe1603.api.service;

import dev.pepe1603.api.entity.User;
import dev.pepe1603.api.repository.UserRepository;
import dev.pepe1603.api.security.OtpChallengeStore;
import dev.pepe1603.api.security.OtpProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Segundo factor TOTP (RFC 6238: HMAC-SHA1, 30 s, 6 dígitos) con códigos de recuperación de un solo uso.
 *
 * <p>Sin dependencias: son cuarenta líneas de criptografía estándar. El secreto se guarda cifrado con
 * AES-GCM; la clave sale de {@code APP_AUTH_TOTP_KEY} o, si falta, de {@code APP_JWT_SECRET}. Rotar esa
 * clave deja inservibles los secretos ya guardados: habría que volver a activar el TOTP (los códigos de
 * recuperación, que son hashes, siguen valiendo).
 */
@Service
public class TotpService {

    /** Marca del challenge de login que espera TOTP. No es un hash SHA-256, así que el OTP por email nunca la acepta. */
    public static final String CHALLENGE_MARK = "totp";

    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int DIGITS = 6;
    private static final int STEP_SECONDS = 30;
    private static final int RECOVERY_CODES = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final OtpChallengeStore challengeStore;
    private final OtpProperties otpProperties;
    private final SecretKeySpec key;

    public TotpService(UserRepository userRepository, OtpChallengeStore challengeStore, OtpProperties otpProperties,
            @Value("${APP_AUTH_TOTP_KEY:${APP_JWT_SECRET}}") String keyMaterial) {
        this.userRepository = userRepository;
        this.challengeStore = challengeStore;
        this.otpProperties = otpProperties;
        this.key = new SecretKeySpec(sha256(keyMaterial.getBytes(StandardCharsets.UTF_8)), "AES");
    }

    /** Challenge de login que se resuelve con TOTP o con un código de recuperación. */
    public String createLoginChallenge(String email) {
        return challengeStore.create(email, CHALLENGE_MARK, Duration.ofSeconds(otpProperties.getTtlSeconds()));
    }

    public boolean isTotpChallenge(String challengeId) {
        return challengeId != null && challengeStore.peek(challengeId)
                .filter(c -> CHALLENGE_MARK.equals(c.codeHash())).isPresent();
    }

    /** Alta: genera un secreto nuevo, lo guarda sin activar y lo devuelve en base32 para la app. */
    public String startSetup(User user) {
        byte[] raw = new byte[20];
        RANDOM.nextBytes(raw);
        user.setTotpSecret(encrypt(raw));
        user.setTotpEnabled(false);
        user.setTotpLastStep(0L);
        user.setTotpRecoveryHashes(null);
        userRepository.save(user);
        return base32(raw);
    }

    /** Confirma el alta con un código de la app. Devuelve los códigos de recuperación (solo se ven ahora). */
    public Optional<List<String>> confirmSetup(User user, String code) {
        if (user.getTotpSecret() == null || Boolean.TRUE.equals(user.getTotpEnabled()) || !acceptTotp(user, code)) {
            return Optional.empty();
        }
        user.setTotpEnabled(true);
        return Optional.of(newRecoveryCodes(user));
    }

    public List<String> newRecoveryCodes(User user) {
        List<String> codes = new ArrayList<>();
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODES; i++) {
            String code = randomBase32(10);
            codes.add(code.substring(0, 5) + "-" + code.substring(5));
            hashes.add(hashRecovery(code));
        }
        user.setTotpRecoveryHashes(String.join(",", hashes));
        userRepository.save(user);
        return codes;
    }

    public void disable(User user) {
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        user.setTotpLastStep(0L);
        user.setTotpRecoveryHashes(null);
        userRepository.save(user);
    }

    public int recoveryCodesLeft(User user) {
        String hashes = user.getTotpRecoveryHashes();
        return hashes == null || hashes.isBlank() ? 0 : hashes.split(",").length;
    }

    /**
     * Segundo paso del login: el código es de la app (6 dígitos) o de recuperación. Los intentos se cuentan
     * por challenge igual que en el OTP por email; acertar gasta el challenge.
     */
    public Optional<User> verifyLogin(String challengeId, String code) {
        if (challengeId == null || challengeId.isBlank() || code == null || code.isBlank()) {
            return Optional.empty();
        }
        Optional<OtpChallengeStore.OtpChallenge> challenge = challengeStore.peek(challengeId)
                .filter(c -> CHALLENGE_MARK.equals(c.codeHash()));
        Optional<User> user = challenge.flatMap(c -> userRepository.findByEmail(c.email()))
                .filter(u -> Boolean.TRUE.equals(u.getTotpEnabled()));
        if (user.isEmpty()) {
            return Optional.empty();
        }
        boolean ok = acceptTotp(user.get(), code) || acceptRecovery(user.get(), code);
        if (!ok) {
            if (challengeStore.incrementAttempts(challengeId) >= otpProperties.getMaxAttempts()) {
                challengeStore.delete(challengeId);
            }
            return Optional.empty();
        }
        challengeStore.delete(challengeId);
        return user;
    }

    /** Código de 6 dígitos de la ventana actual (±1 intervalo por desfase de reloj), una sola vez por intervalo. */
    boolean acceptTotp(User user, String code) {
        String digits = code.strip();
        if (user.getTotpSecret() == null || !digits.matches("\\d{" + DIGITS + "}")) {
            return false;
        }
        byte[] secret = decrypt(user.getTotpSecret());
        long now = System.currentTimeMillis() / 1000 / STEP_SECONDS;
        for (long step = now - 1; step <= now + 1; step++) {
            if (step > user.getTotpLastStep() && constantEquals(totp(secret, step), digits)) {
                user.setTotpLastStep(step);
                userRepository.save(user);
                return true;
            }
        }
        return false;
    }

    private boolean acceptRecovery(User user, String code) {
        String hashes = user.getTotpRecoveryHashes();
        if (hashes == null || hashes.isBlank()) {
            return false;
        }
        String hash = hashRecovery(code.replace("-", "").replace(" ", "").toUpperCase());
        List<String> left = new ArrayList<>(Arrays.asList(hashes.split(",")));
        if (!left.remove(hash)) {
            return false;
        }
        user.setTotpRecoveryHashes(String.join(",", left));
        userRepository.save(user);
        return true;
    }

    static String totp(byte[] secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int o = h[h.length - 1] & 0x0f;
            int bin = ((h[o] & 0x7f) << 24) | ((h[o + 1] & 0xff) << 16) | ((h[o + 2] & 0xff) << 8) | (h[o + 3] & 0xff);
            return String.format("%0" + DIGITS + "d", bin % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 no disponible", e);
        }
    }

    static String base32(byte[] data) {
        StringBuilder out = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                out.append(BASE32.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            out.append(BASE32.charAt((buffer << (5 - bits)) & 31));
        }
        return out.toString();
    }

    private static String randomBase32(int length) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++) {
            out.append(BASE32.charAt(RANDOM.nextInt(32)));
        }
        return out.toString();
    }

    private static boolean constantEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String hashRecovery(String code) {
        return HexFormat.of().formatHex(sha256(code.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private String encrypt(byte[] plain) {
        try {
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] enc = cipher.doFinal(plain);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + enc.length).put(iv).put(enc).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el secreto TOTP", e);
        }
    }

    private byte[] decrypt(String stored) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOfRange(all, 0, 12)));
            return cipher.doFinal(all, 12, all.length - 12);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar el secreto TOTP (¿cambió la clave?)", e);
        }
    }
}

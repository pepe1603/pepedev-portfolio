package dev.pepe1603.api.security;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Getter
@Component
public class OtpProperties {

    @Value("${APP_AUTH_OTP_TTL:300}")
    private long ttlSeconds;

    @Value("${APP_AUTH_OTP_MAX_ATTEMPTS:5}")
    private int maxAttempts;
}
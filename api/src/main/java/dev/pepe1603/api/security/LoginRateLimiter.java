package dev.pepe1603.api.security;

import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class LoginRateLimiter {

    private static final String IP_PREFIX = "rl:login:ip:";
    private static final String EMAIL_PREFIX = "rl:login:email:";

    private final StringRedisTemplate redis;
    private final RateLimitProperties properties;

    public LoginRateLimiter(StringRedisTemplate redis, RateLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public boolean isBlocked(String ip, String email) {
        return overLimit(IP_PREFIX + ip, properties.getMaxAttemptsPerIp())
                || overLimit(EMAIL_PREFIX + email, properties.getMaxAttemptsPerEmail());
    }

    /** Registra el fallo y devuelve los intentos que quedan antes del bloqueo (0 si ya se agotaron). */
    public long recordFailure(String ip, String email) {
        long byIp = properties.getMaxAttemptsPerIp() - increment(IP_PREFIX + ip);
        long byEmail = properties.getMaxAttemptsPerEmail() - increment(EMAIL_PREFIX + email);
        return Math.max(0, Math.min(byIp, byEmail));
    }

    /**
     * Segundos que faltan para que caduque el bloqueo (el contador que más tarde en expirar de los
     * que superan el límite). 0 si no se puede saber: el llamador cae a la ventana completa.
     */
    public long retryAfterSeconds(String ip, String email) {
        return Math.max(
                overLimit(IP_PREFIX + ip, properties.getMaxAttemptsPerIp()) ? ttl(IP_PREFIX + ip) : 0,
                overLimit(EMAIL_PREFIX + email, properties.getMaxAttemptsPerEmail()) ? ttl(EMAIL_PREFIX + email) : 0);
    }

    private long ttl(String key) {
        Long seconds = redis.getExpire(key, TimeUnit.SECONDS);
        return seconds == null || seconds < 0 ? 0 : seconds;
    }

    public void onSuccess(String ip, String email) {
        redis.delete(IP_PREFIX + ip);
        redis.delete(EMAIL_PREFIX + email);
    }

    private boolean overLimit(String key, long max) {
        String value = redis.opsForValue().get(key);
        return value != null && Long.parseLong(value) >= max;
    }

    private long increment(String key) {
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, properties.getWindowSeconds(), TimeUnit.SECONDS);
        }
        return count == null ? 0 : count;
    }
}
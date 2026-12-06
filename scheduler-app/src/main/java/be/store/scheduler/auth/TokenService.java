package be.store.scheduler.auth;

import be.store.scheduler.common.AppProperties;
import be.store.scheduler.employee.Employee;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class TokenService {

    private static final int TOKEN_BYTES = 32;

    private final AuthTokenRepository tokens;
    private final AppProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TokenService(AuthTokenRepository tokens, AppProperties properties, Clock clock) {
        this.tokens = tokens;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String issue(Employee employee, TokenType type) {
        Instant now = Instant.now(clock);
        tokens.revokeAll(employee.getId(), type, now);
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new AuthToken(employee, hash(raw), type, now, now.plus(validity(type))));
        return raw;
    }

    @Transactional(readOnly = true)
    public Optional<AuthToken> findUsable(String raw, TokenType type) {
        if (raw == null || raw.isBlank() || raw.length() > 100) {
            return Optional.empty();
        }
        Instant now = Instant.now(clock);
        return tokens.findByTokenHash(hash(raw))
                .filter(t -> t.getType() == type && t.isUsable(now));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void markUsed(AuthToken token) {
        token.markUsed(Instant.now(clock));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeAll(Employee employee) {
        tokens.revokeAll(employee.getId(), Instant.now(clock));
    }

    public Duration validity(TokenType type) {
        return type == TokenType.INVITE ? properties.tokens().inviteValidity() : properties.tokens().resetValidity();
    }

    static String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

package fr.cnrs.opentheso.ws.openapi.v1.routes.users;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freine la recherche de mot de passe par essais successifs sur la connexion de l'API V1 :
 * après {@value #MAX_FAILURES} échecs pour un même identifiant, la connexion est refusée pendant 15 minutes.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration BLOCK = Duration.ofMinutes(15);

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String login) {
        Attempts current = attempts.get(key(login));
        if (current == null) {
            return false;
        }
        if (Instant.now(clock).isAfter(current.since().plus(BLOCK))) {
            attempts.remove(key(login));
            return false;
        }
        return current.failures() >= MAX_FAILURES;
    }

    public void recordFailure(String login) {
        Instant now = Instant.now(clock);
        attempts.compute(key(login), (k, previous) ->
                previous == null || now.isAfter(previous.since().plus(BLOCK))
                        ? new Attempts(1, now)
                        : new Attempts(previous.failures() + 1, previous.since()));
    }

    public void recordSuccess(String login) {
        attempts.remove(key(login));
    }

    private static String key(String login) {
        return StringUtils.trimToEmpty(login).toLowerCase(Locale.ROOT);
    }

    private record Attempts(int failures, Instant since) {
    }
}

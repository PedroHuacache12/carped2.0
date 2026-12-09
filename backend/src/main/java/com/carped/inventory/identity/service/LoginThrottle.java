package com.carped.inventory.identity.service;

import com.carped.inventory.common.exception.TooManyAttemptsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freno contra adivinar contraseñas: N fallos por (correo + IP) y un tope mayor por IP dentro de la ventana.
 * Está en memoria: sirve para una sola instancia (la que se despliega); con varias habría que moverlo a la BD o a un proxy.
 */
@Component
public class LoginThrottle {
    private final ConcurrentHashMap<String, Deque<Long>> failures = new ConcurrentHashMap<>();
    private final int maxPerAccount;
    private final long windowMillis;

    public LoginThrottle(@Value("${app.security.login-max-failures:5}") int maxPerAccount, @Value("${app.security.login-window-minutes:15}") long windowMinutes) {
        this.maxPerAccount = maxPerAccount;
        this.windowMillis = Duration.ofMinutes(windowMinutes).toMillis();
    }

    private String accountKey(String email, String ip) { return "a|" + email + "|" + ip; }
    private String ipKey(String ip) { return "i|" + ip; }

    /** Lanza TooManyAttemptsException si esa cuenta/IP ya agotó sus intentos. */
    public void check(String email, String ip) {
        long wait = Math.max(wait(accountKey(email, ip), maxPerAccount), wait(ipKey(ip), maxPerAccount * 6));
        if (wait > 0) throw new TooManyAttemptsException(wait);
    }

    public void failed(String email, String ip) { record(accountKey(email, ip)); record(ipKey(ip)); }

    public void succeeded(String email, String ip) { failures.remove(accountKey(email, ip)); }

    private void record(String key) {
        long now = System.currentTimeMillis();
        failures.compute(key, (k, q) -> { Deque<Long> d = q == null ? new ArrayDeque<>() : q; prune(d, now); d.addLast(now); return d; });
        if (failures.size() > 10_000) failures.entrySet().removeIf(e -> { synchronized (e.getValue()) { prune(e.getValue(), now); return e.getValue().isEmpty(); } });
    }

    private long wait(String key, int max) {
        Deque<Long> d = failures.get(key);
        if (d == null) return 0;
        long now = System.currentTimeMillis();
        synchronized (d) {
            prune(d, now);
            return d.size() >= max ? Math.max(1, (d.peekFirst() + windowMillis - now) / 1000) : 0;
        }
    }

    private void prune(Deque<Long> d, long now) { while (!d.isEmpty() && d.peekFirst() < now - windowMillis) d.pollFirst(); }
}

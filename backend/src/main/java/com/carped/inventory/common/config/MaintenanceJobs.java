package com.carped.inventory.common.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Limpieza diaria: los refresh tokens vencidos o revocados hace más de una semana no sirven para nada (ni para investigar). */
@Component @EnableScheduling @RequiredArgsConstructor
public class MaintenanceJobs {
    private static final Logger log = LoggerFactory.getLogger(MaintenanceJobs.class);
    private final JdbcTemplate jdbc;

    @Scheduled(cron = "0 30 3 * * *")
    public void purgeRefreshTokens() {
        int n = jdbc.update("DELETE FROM refresh_token WHERE expires_at < now() - interval '7 days' OR revoked_at < now() - interval '7 days'");
        log.info("Limpieza de sesiones: {} refresh tokens eliminados", n);
    }
}

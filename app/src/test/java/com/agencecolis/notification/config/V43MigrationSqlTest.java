package com.agencecolis.notification.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class V43MigrationSqlTest {

    @Test
    void v43IsAdditiveAndNeverDeletesHistory() throws Exception {
        Path path = Path.of("src/main/resources/db/migration/V43__notification_delivery_envoy.sql");
        String sql = Files.readString(path).toLowerCase();
        assertThat(sql).doesNotContain("delete from");
        assertThat(sql).doesNotContain("set idempotency_key_hash = md5");
        assertThat(sql).contains("where idempotency_key_hash is not null");
        assertThat(sql).doesNotContain("alter column idempotency_key_hash set not null");
    }
}
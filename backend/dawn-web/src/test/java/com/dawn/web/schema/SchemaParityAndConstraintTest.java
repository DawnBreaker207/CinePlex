package com.dawn.web.schema;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway migration hygiene & schema constraint guard (Auction-style squashed domain layout V1..V8).
 */
class SchemaParityAndConstraintTest {

    private static final Pattern VERSION_PATTERN = Pattern.compile("^V(\\d+)__.*\\.sql$");

    @Test
    @DisplayName("G18: Flyway migrations V1..V18 have unique monotonic versions and non-empty SQL")
    void flywayMigrations_haveUniqueVersionsAndValidFiles() throws IOException {
        Path migrationDir = Path.of("src", "main", "resources", "db", "migration", "schema");
        assertThat(migrationDir).exists();

        List<Path> files;
        try (var stream = Files.list(migrationDir)) {
            files = stream.filter(p -> p.getFileName().toString().endsWith(".sql"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
        assertThat(files).hasSize(18);

        Set<Integer> seenVersions = new HashSet<>();
        for (Path file : files) {
            Matcher matcher = VERSION_PATTERN.matcher(file.getFileName().toString());
            assertThat(matcher.matches())
                    .as("Migration filename must match V<n>__desc.sql: %s", file.getFileName())
                    .isTrue();
            int version = Integer.parseInt(matcher.group(1));
            assertThat(seenVersions.add(version))
                    .as("Duplicate Flyway version detected: V%d", version)
                    .isTrue();
            assertThat(Files.readString(file).trim()).isNotEmpty();
        }

        assertThat(seenVersions).containsExactlyInAnyOrder(
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18);
    }

    @Test
    @DisplayName("G17: Squashed domain migrations preserve RESTRICT FKs, CHECK constraints, and audit triggers")
    void domainMigrations_enforceRestrictChecksAndTriggers() throws IOException {
        Path dir = Path.of("src", "main", "resources", "db", "migration", "schema");
        String v5 = Files.readString(dir.resolve("V5__booking_and_combo.sql"));
        String v6 = Files.readString(dir.resolve("V6__payment_events_audit.sql"));
        String v8 = Files.readString(dir.resolve("V8__seed_reference.sql"));

        assertThat(v5)
                .contains("ck_combos_price_pos")
                .contains("ck_reservation_combos_qty")
                .contains("ck_reservation_combos_price")
                .contains("ON DELETE RESTRICT")
                .contains("VIETQR");
        assertThat(v6)
                .contains("trg_audit_log_no_update")
                .contains("trg_audit_log_no_delete")
                .contains("entry_hash");
        assertThat(v8)
                .contains("COMBO-SOLO")
                .contains("'OWNER'");
    }
}

package com.agencecolis.payments.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentsNotificationDecouplingTest {

    @Test
    void paymentsMainSourcesDoNotImportNotificationInternals() throws IOException {
        Path payments = Path.of("src/main/java/com/agencecolis/payments");
        if (!Files.isDirectory(payments)) {
            payments = Path.of("app/src/main/java/com/agencecolis/payments");
        }
        try (Stream<Path> files = Files.walk(payments)) {
            List<Path> offenders = files
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> containsNotificationImport(path))
                    .toList();
            assertThat(offenders).isEmpty();
        }
    }

    @Test
    void notificationMainSourcesDoNotImportProviderInternals() throws IOException {
        Path notification = Path.of("src/main/java/com/agencecolis/notification");
        if (!Files.isDirectory(notification)) {
            notification = Path.of("app/src/main/java/com/agencecolis/notification");
        }
        try (Stream<Path> files = Files.walk(notification)) {
            List<Path> offenders = files
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> containsImport(path, "com.agencecolis.provider"))
                    .toList();
            assertThat(offenders).isEmpty();
        }
    }

    private static boolean containsNotificationImport(Path path) {
        return containsImport(path, "com.agencecolis.notification");
    }

    private static boolean containsImport(Path path, String pkg) {
        try {
            return Files.readString(path).contains("import " + pkg);
        } catch (IOException ex) {
            throw new IllegalStateException(path.toString(), ex);
        }
    }
}

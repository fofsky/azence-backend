package com.agencecolis.identity.service;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotpServiceTest {

    @Test
    void acceptsTheCurrentCodeAndRejectsAnother() throws CodeGenerationException {
        TotpService service = new TotpService();
        String secret = service.generateSecret();
        long counter = Instant.now().getEpochSecond() / 30;
        String code = new DefaultCodeGenerator().generate(secret, counter);

        assertTrue(service.verify(secret, code));
        assertFalse(service.verify(secret, "000000".equals(code) ? "111111" : "000000"));
    }
}

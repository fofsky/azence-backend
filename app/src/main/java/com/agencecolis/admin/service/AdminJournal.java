package com.agencecolis.admin.service;

import com.agencecolis.admin.domain.JournalEntry;
import com.agencecolis.admin.repo.JournalEntryRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminJournal {

    private final JournalEntryRepository journalEntryRepository;
    private final UserRepository userRepository;

    @Transactional
    public void record(JwtPrincipal principal, String action, String targetLabel, String targetPath) {
        String operator = userRepository.findById(principal.id())
                .map(user -> user.getEmail() == null ? "" : user.getEmail())
                .filter(label -> !label.isBlank())
                .orElse("Administrateur");
        journalEntryRepository.save(new JournalEntry(
                UUID.randomUUID(),
                Instant.now(),
                operator,
                action,
                targetLabel,
                targetPath
        ));
    }

    @Transactional
    public void recordSystem(String action, String targetLabel, String targetPath) {
        journalEntryRepository.save(new JournalEntry(
                UUID.randomUUID(),
                Instant.now(),
                "Système",
                action,
                targetLabel,
                targetPath
        ));
    }
}
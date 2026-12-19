package com.agencecolis.identity.service;

import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountSeeder implements ApplicationRunner {

    static final String EMAIL = "ousmanefof@gmail.com";
    static final String PASSWORD = "azence@dmin";

    private final UserRepository userRepository;
    private final CredentialRepository credentialRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        userRepository.findByEmailIgnoreCase(EMAIL).ifPresentOrElse(this::ensureAdmin, this::createAdmin);
    }

    private void createAdmin() {
        UUID userId = UUID.randomUUID();
        User created = new User(userId, EMAIL, Role.ADMIN, null, null, null, Instant.now());
        created.setSuperAdmin(true);
        userRepository.save(created);
        credentialRepository.save(new Credential(userId, passwordEncoder.encode(PASSWORD)));
        log.info("Created admin account {}", EMAIL);
    }

    private void ensureAdmin(User user) {
        if (user.getRole() != Role.ADMIN) {
            user.assignRole(Role.ADMIN);
        }
        userRepository.findByRole(Role.ADMIN).stream()
                .filter(other -> !other.getId().equals(user.getId()) && other.isSuperAdmin())
                .forEach(other -> other.setSuperAdmin(false));
        userRepository.flush();
        user.setSuperAdmin(true);
        userRepository.save(user);
        Credential credential = credentialRepository.findById(user.getId())
                .orElseGet(() -> new Credential(user.getId(), passwordEncoder.encode(PASSWORD)));
        if (!passwordEncoder.matches(PASSWORD, credential.getPasswordHash())) {
            credential.setPasswordHash(passwordEncoder.encode(PASSWORD));
            credentialRepository.save(credential);
            log.info("Reset password for admin account {}", EMAIL);
        }
    }
}

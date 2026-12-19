package com.agencecolis.notification.repo;

import com.agencecolis.notification.domain.ContactLead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ContactLeadRepository extends JpaRepository<ContactLead, UUID> {
}

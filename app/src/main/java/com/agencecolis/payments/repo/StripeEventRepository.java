package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.StripeEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StripeEventRepository extends JpaRepository<StripeEvent, String> {
}

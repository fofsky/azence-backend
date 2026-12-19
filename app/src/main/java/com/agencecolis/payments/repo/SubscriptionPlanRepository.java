package com.agencecolis.payments.repo;

import com.agencecolis.payments.domain.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, String> {

    List<SubscriptionPlan> findAllByOrderByCodeAsc();
}

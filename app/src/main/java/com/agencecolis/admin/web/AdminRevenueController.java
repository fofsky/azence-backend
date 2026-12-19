package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminRevenueService;
import com.agencecolis.admin.web.dto.AdminPayoutResponse;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AdminRevenueController {

    private final AdminRevenueService adminRevenueService;

    @GetMapping("/api/admin/revenues/payouts")
    List<AdminPayoutResponse> payouts() {
        return adminRevenueService.listPayouts(SecuritySupport.requireUser());
    }
}
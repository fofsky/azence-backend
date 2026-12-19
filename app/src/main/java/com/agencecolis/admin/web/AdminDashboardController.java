package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminDashboardService;
import com.agencecolis.admin.web.dto.AdminDashboardResponse;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/api/admin/dashboard")
    AdminDashboardResponse dashboard() {
        return adminDashboardService.dashboard(SecuritySupport.requireUser());
    }
}
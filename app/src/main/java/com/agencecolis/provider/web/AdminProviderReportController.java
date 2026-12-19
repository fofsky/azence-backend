package com.agencecolis.provider.web;

import com.agencecolis.platform.security.SecuritySupport;
import com.agencecolis.provider.service.AdminProviderReportService;
import com.agencecolis.provider.web.dto.AdminProviderReportResponse;
import com.agencecolis.provider.web.dto.ProviderReportSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminProviderReportController {

    private final AdminProviderReportService adminProviderReportService;

    @GetMapping("/api/admin/provider-reports")
    List<AdminProviderReportResponse> list(
            @RequestParam(required = false) UUID providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return adminProviderReportService.list(SecuritySupport.requireUser(), providerId, page, size);
    }

    @GetMapping("/api/admin/providers/{id}/report-summary")
    ProviderReportSummaryResponse summary(@PathVariable UUID id) {
        return adminProviderReportService.summary(SecuritySupport.requireUser(), id);
    }
}
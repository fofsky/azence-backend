package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminDisputeService;
import com.agencecolis.admin.web.dto.AdminDisputeResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminDisputeController {

    private final AdminDisputeService adminDisputeService;

    @GetMapping("/api/admin/disputes")
    List<AdminDisputeResponse> list(@RequestParam(required = false) String ref) {
        return adminDisputeService.list(SecuritySupport.requireUser(), ref);
    }

    @GetMapping("/api/admin/disputes/{id}")
    AdminDisputeResponse get(@PathVariable UUID id) {
        return adminDisputeService.get(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/disputes/{id}/progress")
    AdminDisputeResponse progress(@PathVariable UUID id) {
        return adminDisputeService.takeCharge(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/disputes/{id}/notes")
    AdminDisputeResponse note(@PathVariable UUID id, @Valid @RequestBody NoteRequest request) {
        return adminDisputeService.addNote(SecuritySupport.requireUser(), id, request.text());
    }

    @PostMapping("/api/admin/disputes/{id}/close")
    AdminDisputeResponse close(@PathVariable UUID id, @Valid @RequestBody CloseRequest request) {
        return adminDisputeService.close(
                SecuritySupport.requireUser(),
                id,
                request.decision(),
                request.refundPayer(),
                request.reason()
        );
    }

    public record NoteRequest(@NotBlank @Size(max = 1000) String text) {
    }

    public record CloseRequest(
            @NotBlank String decision,
            String refundPayer,
            @NotBlank @Size(max = 500) String reason
    ) {
    }
}
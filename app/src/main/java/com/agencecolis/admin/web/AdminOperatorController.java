package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminOperatorService;
import com.agencecolis.admin.service.AdminOperatorService.OperatorAccount;
import com.agencecolis.admin.service.AdminOperatorService.OperatorList;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminOperatorController {

    private final AdminOperatorService adminOperatorService;

    @GetMapping("/api/admin/operators")
    OperatorList list() {
        return adminOperatorService.list(SecuritySupport.requireUser());
    }

    @PostMapping("/api/admin/operators")
    @ResponseStatus(HttpStatus.CREATED)
    OperatorAccount create(@Valid @RequestBody CreateOperatorRequest request) {
        return adminOperatorService.create(SecuritySupport.requireUser(), request.displayName(), request.email());
    }

    @PutMapping("/api/admin/operators/{id}/permissions")
    OperatorAccount permissions(@PathVariable UUID id, @Valid @RequestBody PermissionsRequest request) {
        return adminOperatorService.replacePermissions(SecuritySupport.requireUser(), id, request.permissions());
    }

    public record CreateOperatorRequest(
            @NotBlank @Size(min = 2, max = 160) String displayName,
            @NotBlank @Email String email
    ) {
    }

    public record PermissionsRequest(List<@NotBlank @Size(max = 64) String> permissions) {
    }
}

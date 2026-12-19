package com.agencecolis.identity.web;

import com.agencecolis.identity.service.PushTokenService;
import com.agencecolis.identity.web.dto.PushTokenRequest;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PushTokenController {

    private final PushTokenService pushTokenService;

    @PostMapping("/api/me/push-token")
    public ResponseEntity<Void> save(@Valid @RequestBody PushTokenRequest request) {
        pushTokenService.save(SecuritySupport.requireUser().id(), request.token(), request.platform());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/me/push-token")
    public ResponseEntity<Void> delete(@Valid @RequestBody PushTokenRequest request) {
        pushTokenService.delete(SecuritySupport.requireUser().id(), request.token());
        return ResponseEntity.noContent().build();
    }
}

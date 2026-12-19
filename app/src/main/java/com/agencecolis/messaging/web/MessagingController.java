package com.agencecolis.messaging.web;

import com.agencecolis.messaging.service.MessageReportService;
import com.agencecolis.messaging.service.MessagingService;
import com.agencecolis.messaging.web.dto.ReportMessageResponse;
import com.agencecolis.messaging.web.dto.MessageCreatedResponse;
import com.agencecolis.messaging.web.dto.ThreadDetailResponse;
import com.agencecolis.messaging.web.dto.ThreadSummaryResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class MessagingController {

    private final MessagingService messagingService;
    private final MessageReportService messageReportService;

    @PostMapping("/api/threads")
    ThreadDetailResponse open(@Valid @RequestBody OpenThreadRequest request) {
        return messagingService.open(
                SecuritySupport.requireUser(),
                request.subjectType().name(),
                request.subjectId(),
                request.peerUserId()
        );
    }

    @GetMapping("/api/threads")
    List<ThreadSummaryResponse> inbox() {
        return messagingService.inbox(SecuritySupport.requireUser());
    }

    @GetMapping("/api/threads/{id}")
    ThreadDetailResponse thread(@PathVariable UUID id) {
        return messagingService.get(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/threads/{id}/messages")
    MessageCreatedResponse post(@PathVariable UUID id, @Valid @RequestBody PostMessageRequest request) {
        return messagingService.post(
                SecuritySupport.requireUser(),
                id,
                request.text(),
                request.imageKey()
        );
    }

    @PostMapping("/api/threads/{threadId}/messages/{messageId}/report")
    ReportMessageResponse report(
            @PathVariable UUID threadId,
            @PathVariable UUID messageId,
            @Valid @RequestBody ReportMessageRequest request
    ) {
        return messageReportService.report(
                SecuritySupport.requireUser(),
                threadId,
                messageId,
                request.reason()
        );
    }

    public enum SubjectType {
        OFFER,
        SHIPMENT
    }

    public record OpenThreadRequest(
            @NotNull SubjectType subjectType,
            @NotNull UUID subjectId,
            @NotNull UUID peerUserId
    ) {
    }

    public record PostMessageRequest(@NotBlank @Size(max = 500) String text, String imageKey) {
    }

    public record ReportMessageRequest(@NotBlank @Size(min = 10, max = 500) String reason) {
    }
}

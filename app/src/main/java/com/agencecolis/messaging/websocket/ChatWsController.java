package com.agencecolis.messaging.websocket;

import com.agencecolis.messaging.service.MessagingService;
import com.agencecolis.messaging.web.dto.MessageCreatedResponse;
import com.agencecolis.platform.security.JwtPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
public class ChatWsController {

    private final MessagingService messagingService;

    @MessageMapping("/threads/{threadId}/send")
    public void send(
            @DestinationVariable UUID threadId,
            @Valid @Payload WsSendMessage payload,
            Principal principal
    ) {
        messagingService.post(requirePrincipal(principal), threadId, payload.text(), payload.imageKey());
    }

    private static JwtPrincipal requirePrincipal(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof JwtPrincipal jwt) {
            return jwt;
        }
        throw new IllegalStateException("Missing JWT principal on STOMP session.");
    }

    public record WsSendMessage(@NotBlank @Size(max = 500) String text, String imageKey) {
    }
}

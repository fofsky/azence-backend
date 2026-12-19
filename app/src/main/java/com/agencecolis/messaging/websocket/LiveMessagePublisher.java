package com.agencecolis.messaging.websocket;

import com.agencecolis.messaging.web.dto.MessageCreatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class LiveMessagePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public void publish(UUID threadId, MessageCreatedResponse message) {
        messagingTemplate.convertAndSend("/topic/threads." + threadId, message);
    }
}

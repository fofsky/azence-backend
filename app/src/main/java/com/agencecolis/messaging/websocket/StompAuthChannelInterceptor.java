package com.agencecolis.messaging.websocket;

import com.agencecolis.messaging.repo.ThreadParticipantRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.UnauthorizedException;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.platform.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final ThreadParticipantRepository participantRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            JwtPrincipal principal = resolvePrincipal(accessor);
            accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
            return message;
        }

        JwtPrincipal principal = currentPrincipal(accessor);
        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            assertCanSubscribe(principal, accessor.getDestination());
        }
        if (StompCommand.SEND.equals(accessor.getCommand())) {
            assertCanSend(principal, accessor.getDestination());
        }
        return message;
    }

    private JwtPrincipal resolvePrincipal(StompHeaderAccessor accessor) {
        Object fromHandshake = accessor.getSessionAttributes() == null
                ? null
                : accessor.getSessionAttributes().get(JwtHandshakeInterceptor.PRINCIPAL_ATTR);
        if (fromHandshake instanceof JwtPrincipal principal) {
            return principal;
        }
        String auth = accessor.getFirstNativeHeader(org.springframework.http.HttpHeaders.AUTHORIZATION);
        String token = JwtTokenProvider.stripBearer(auth);
        if (token == null || token.isBlank()) {
            token = accessor.getFirstNativeHeader("access_token");
        }
        try {
            return jwtTokenProvider.parseAccessToken(token);
        } catch (RuntimeException ex) {
            throw new UnauthorizedException("STOMP CONNECT requires a valid access token.");
        }
    }

    private static JwtPrincipal currentPrincipal(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof JwtPrincipal principal) {
            return principal;
        }
        Object fromHandshake = accessor.getSessionAttributes() == null
                ? null
                : accessor.getSessionAttributes().get(JwtHandshakeInterceptor.PRINCIPAL_ATTR);
        if (fromHandshake instanceof JwtPrincipal principal) {
            accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
            return principal;
        }
        throw new UnauthorizedException("Unauthenticated STOMP session.");
    }

    private void assertCanSubscribe(JwtPrincipal principal, String destination) {
        UUID threadId = parseThreadId(destination, "/topic/threads.");
        if (threadId == null) {
            throw new ForbiddenException("Invalid subscription destination.");
        }
        if (!participantRepository.existsByThreadIdAndUserId(threadId, principal.id())) {
            throw new ForbiddenException("Not a participant of this thread.");
        }
    }

    private void assertCanSend(JwtPrincipal principal, String destination) {
        UUID threadId = parseThreadId(destination, "/app/threads/");
        if (threadId == null) {
            throw new ForbiddenException("Invalid send destination.");
        }
        if (!participantRepository.existsByThreadIdAndUserId(threadId, principal.id())) {
            throw new ForbiddenException("Not a participant of this thread.");
        }
    }

    private static UUID parseThreadId(String destination, String prefix) {
        if (destination == null || !destination.startsWith(prefix)) {
            return null;
        }
        String rest = destination.substring(prefix.length());
        int slash = rest.indexOf('/');
        String idPart = slash >= 0 ? rest.substring(0, slash) : rest;
        try {
            return UUID.fromString(idPart);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}

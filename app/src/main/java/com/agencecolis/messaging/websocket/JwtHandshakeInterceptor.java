package com.agencecolis.messaging.websocket;

import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.platform.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtHandshakeInterceptor implements HandshakeInterceptor {

    public static final String PRINCIPAL_ATTR = "jwtPrincipal";

    private final JwtTokenProvider jwtTokenProvider;

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        try {
            String token = extractToken(request);
            JwtPrincipal principal = jwtTokenProvider.parseAccessToken(token);
            attributes.put(PRINCIPAL_ATTR, principal);
            return true;
        } catch (RuntimeException ex) {
            log.warn("WebSocket handshake rejected: {}", ex.getMessage());
            return false;
        }
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // no-op
    }

    private static String extractToken(ServerHttpRequest request) {
        String bearer = JwtTokenProvider.stripBearer(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        if (bearer != null && !bearer.isBlank()) {
            return bearer;
        }
        if (request instanceof ServletServerHttpRequest servletRequest) {
            String queryToken = servletRequest.getServletRequest().getParameter("access_token");
            if (queryToken != null && !queryToken.isBlank()) {
                return queryToken;
            }
        }
        String query = request.getURI().getQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                String[] kv = part.split("=", 2);
                if (kv.length == 2 && "access_token".equals(kv[0])) {
                    return kv[1];
                }
            }
        }
        throw new IllegalArgumentException("Missing access token for WebSocket.");
    }
}

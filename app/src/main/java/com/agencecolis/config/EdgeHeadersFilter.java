package com.agencecolis.config;

import com.agencecolis.platform.correlation.Correlation;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EdgeHeadersFilter extends OncePerRequestFilter {

    private static final Set<String> CLIENT_IDENTITY_HEADERS = Set.of(
            "x-user-id",
            "x-role",
            "x-provider-kind"
    );

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String incoming = request.getHeader(Correlation.HEADER);
        String correlationId = incoming == null || incoming.isBlank() ? UUID.randomUUID().toString() : incoming;
        response.setHeader(Correlation.HEADER, correlationId);
        filterChain.doFilter(new SanitizedRequest(request, correlationId), response);
    }

    private static final class SanitizedRequest extends HttpServletRequestWrapper {

        private final String correlationId;

        private SanitizedRequest(HttpServletRequest request, String correlationId) {
            super(request);
            this.correlationId = correlationId;
        }

        @Override
        public String getHeader(String name) {
            if (name == null) {
                return null;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (CLIENT_IDENTITY_HEADERS.contains(lower)) {
                return null;
            }
            if (Correlation.HEADER.equalsIgnoreCase(name)) {
                return correlationId;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            String value = getHeader(name);
            if (value == null) {
                return Collections.emptyEnumeration();
            }
            return Collections.enumeration(List.of(value));
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = Collections.list(super.getHeaderNames()).stream()
                    .filter(name -> !CLIENT_IDENTITY_HEADERS.contains(name.toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
            if (names.stream().noneMatch(name -> Correlation.HEADER.equalsIgnoreCase(name))) {
                names.add(Correlation.HEADER);
            }
            return Collections.enumeration(names);
        }
    }
}

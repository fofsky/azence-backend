package com.agencecolis.config;

import com.agencecolis.platform.security.JwtAuthenticationFilter;
import com.agencecolis.platform.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtTokenProvider jwtTokenProvider(
            @Value("${agence.jwt.secret}") String secret,
            @Value("${agence.jwt.access-ttl:PT1H}") Duration accessTtl,
            @Value("${agence.jwt.refresh-ttl:P180D}") Duration refreshTtl
    ) {
        return new JwtTokenProvider(secret, accessTtl, refreshTtl);
    }

    @Bean
    JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        return new JwtAuthenticationFilter(jwtTokenProvider);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter)
            throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/register/shipper",
                                "/api/auth/register/provider",
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout",
                                "/api/auth/otp",
                                "/api/auth/traveler/otp",
                                "/api/auth/traveler/otp/login",
                                "/api/auth/traveler/otp/verify",
                                "/api/auth/traveler/otp/password",
                                "/api/auth/password",
                                "/api/auth/invites/accept",
                                "/api/auth/totp",
                                "/api/contact",
                                "/api/stripe/webhook",
                                "/api/webhooks/envoy"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/providers/*/public",
                                "/api/providers/*/public/cover",
                                "/api/providers/*/reviews",
                                "/api/feed/**",
                                "/api/billing/plans",
                                "/api/billing/stripe-config",
                                "/api/cities"
                        ).permitAll()
                        .requestMatchers("/ws", "/ws/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.getOutputStream().write(
                                    "{\"code\":\"UNAUTHORIZED\",\"message\":\"Authentication required.\"}"
                                            .getBytes(StandardCharsets.UTF_8)
                            );
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.getOutputStream().write(
                                    "{\"code\":\"FORBIDDEN\",\"message\":\"Access denied.\"}"
                                            .getBytes(StandardCharsets.UTF_8)
                            );
                        }))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}

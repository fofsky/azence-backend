package com.agencecolis.notification.config;

import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.notification.mail.EnvoyMailClient;
import com.agencecolis.notification.mail.SmtpEmailSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Configuration
@EnableConfigurationProperties({NotifyProperties.class, EnvoyTemplateSlugs.class})
public class NotifyConfiguration {

    @Bean
    EmailSender emailSender(
            JavaMailSender mailSender,
            NotifyProperties notifyProperties,
            @Value("${spring.mail.password:}") String smtpPassword
    ) {
        return new SmtpEmailSender(mailSender, notifyProperties, smtpPassword);
    }

    @Bean
    Optional<EnvoyMailClient> envoyMailClient(NotifyProperties notifyProperties, RestClient.Builder restClientBuilder) {
        if (notifyProperties.envoy() != null && notifyProperties.envoy().configured()) {
            return Optional.of(new EnvoyMailClient(notifyProperties, restClientBuilder));
        }
        return Optional.empty();
    }
}
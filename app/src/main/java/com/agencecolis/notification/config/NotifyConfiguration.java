package com.agencecolis.notification.config;

import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.notification.mail.EnvoyEmailSender;
import com.agencecolis.notification.mail.SmtpEmailSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(NotifyProperties.class)
public class NotifyConfiguration {

    @Bean
    EmailSender emailSender(
            NotifyProperties notifyProperties,
            JavaMailSender mailSender,
            RestClient.Builder restClientBuilder,
            @Value("${spring.mail.password:}") String smtpPassword
    ) {
        if (notifyProperties.envoy() != null && notifyProperties.envoy().configured()) {
            return new EnvoyEmailSender(notifyProperties, restClientBuilder);
        }
        return new SmtpEmailSender(mailSender, notifyProperties, smtpPassword);
    }
}

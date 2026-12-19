package com.agencecolis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@Modulithic(sharedModules = "platform")
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class AgenceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgenceApplication.class, args);
    }
}

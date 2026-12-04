package com.example.tvboxserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class TvBoxServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TvBoxServerApplication.class, args);
    }
}

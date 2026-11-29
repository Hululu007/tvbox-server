package com.example.tvboxserver.web;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(VersionProperties.class)
public class ApiConfig {
}

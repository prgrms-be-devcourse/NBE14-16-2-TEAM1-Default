package com.linkproject.auth.social;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(SocialLoginProperties.class)
public class SocialLoginConfig {
}

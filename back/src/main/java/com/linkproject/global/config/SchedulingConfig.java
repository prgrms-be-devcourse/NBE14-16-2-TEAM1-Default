package com.linkproject.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** {@code @Scheduled} 작업을 켠다. 실행 시각은 application.yml에 두고, 각 도메인의 scheduler 패키지에 작업을 만든다. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

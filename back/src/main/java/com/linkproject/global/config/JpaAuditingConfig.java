package com.linkproject.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * BaseTimeEntity·BaseCreatedTimeEntity의 created_at, updated_at을 자동으로 채운다.
 * 메인 클래스가 아니라 별도 설정에 두어, JPA를 쓰지 않는 슬라이스 테스트(@WebMvcTest)가 깨지지 않게 한다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}

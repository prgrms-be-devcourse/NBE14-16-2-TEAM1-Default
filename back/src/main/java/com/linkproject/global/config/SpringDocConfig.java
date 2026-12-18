package com.linkproject.global.config;

import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Configuration;

import com.linkproject.global.security.LoginMember;

/**
 * Swagger(springdoc) 설정. Bearer 인증 스키마는 #13에서 추가한다.
 */
@Configuration
public class SpringDocConfig {

	static {
		// @LoginMember 파라미터는 서버가 토큰에서 채우는 값이라 API 입력값으로 문서에 나오지 않게 한다
		SpringDocUtils.getConfig().addAnnotationsToIgnore(LoginMember.class);
	}
}

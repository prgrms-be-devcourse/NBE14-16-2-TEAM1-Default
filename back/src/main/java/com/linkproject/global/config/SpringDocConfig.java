package com.linkproject.global.config;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.linkproject.global.security.LoginMember;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.tags.Tag;

/**
 * Swagger(springdoc) 설정. 문서 정보와 태그 순서를 정한다.
 */
@Configuration
public class SpringDocConfig {

	/** 화면에 나오는 순서. Controller의 {@code @Tag(name = ...)}은 이 이름을 그대로 쓴다. */
	private static final List<Tag> TAGS = List.of(
		tag("Auth", "회원가입·로그인·토큰 재발급·로그아웃"),
		tag("Member", "내 정보·비밀번호 변경·탈퇴"),
		tag("Collection", "서랍 생성·조회·수정·삭제"),
		tag("Link", "링크 추가·조회·수정·삭제"),
		tag("Reminder", "읽음·마감일·검색·알림"),
		tag("Todo", "할 일"),
		tag("Agent", "AI 에이전트 대화·제안"),
		tag("Briefing", "오늘의 브리핑"),
		tag("Admin", "관리자"));

	static {
		// @LoginMember 파라미터는 서버가 토큰에서 채우는 값이라 API 입력값으로 문서에 나오지 않게 한다
		SpringDocUtils.getConfig().addAnnotationsToIgnore(LoginMember.class);
	}

	@Bean
	public OpenAPI openApi() {
		return new OpenAPI()
			.info(new Info()
				.title("링크서랍 API")
				.description("흩어진 링크를 서랍별로 모아 관리하는 서비스의 API 문서")
				.version("v1"));
	}

	/** springdoc이 문서를 만들면서 태그 순서를 섞으므로, 다 만든 뒤에 정한 순서로 다시 넣는다. */
	@Bean
	public OpenApiCustomizer tagOrderCustomizer() {
		return openApi -> openApi.setTags(TAGS);
	}

	private static Tag tag(String name, String description) {
		return new Tag().name(name).description(description);
	}
}

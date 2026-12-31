package com.linkproject.global.config;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import com.linkproject.global.security.LoginMember;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;

/**
 * Swagger(springdoc) 설정. 문서 정보, 태그 순서, Bearer 인증, 공통 에러 응답을 정한다.
 */
@Configuration
public class SpringDocConfig {

	private static final String BEARER_AUTH = "bearerAuth";

	private static final List<PathPattern> PUBLIC_PATH_PATTERNS = SecurityConfig.PUBLIC_PATHS.stream()
		.map(PathPatternParser.defaultInstance::parse)
		.toList();

	private static final PathPattern ADMIN_PATH_PATTERN =
		PathPatternParser.defaultInstance.parse(SecurityConfig.ADMIN_PATH);

	/** 화면에 나오는 순서. Controller의 {@code @Tag(name = ...)}은 이 이름을 그대로 쓴다. */
	private static final List<Tag> TAGS = List.of(
		tag("Auth", "회원가입·로그인·토큰 재발급·로그아웃"),
		tag("Member", "내 정보·이메일 알림 설정·비밀번호 변경·탈퇴"),
		tag("Collection", "서랍 생성·조회·수정·삭제"),
		tag("Link", "링크 추가·조회·검색·수정·삭제"),
		tag("Reminder", "읽음·마감일·알림"),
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
				.version("v1"))
			.components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
				.type(SecurityScheme.Type.HTTP)
				.scheme("bearer")
				.bearerFormat("JWT")
				.description("로그인 응답의 accessToken을 넣는다. \"Bearer \"는 자동으로 붙으므로 토큰만 넣는다.")));
	}

	/** springdoc이 문서를 만들면서 태그 순서를 섞으므로, 다 만든 뒤에 정한 순서로 다시 넣는다. */
	@Bean
	public OpenApiCustomizer tagOrderCustomizer() {
		return openApi -> openApi.setTags(TAGS);
	}

	/**
	 * 토큰이 필요한 API에만 자물쇠를 표시하고, Authorize에 넣은 토큰을 보내게 한다.
	 * 여러 API가 똑같이 돌려주는 에러 응답({@link CommonErrorResponses})도 함께 붙인다.
	 */
	@Bean
	public OpenApiCustomizer apiCommonCustomizer() {
		return openApi -> {
			CommonErrorResponses.register(openApi.getComponents());
			openApi.getPaths().forEach((path, pathItem) -> {
				boolean tokenRequired = !isPublic(path);
				boolean adminOnly = ADMIN_PATH_PATTERN.matches(PathContainer.parsePath(path));
				pathItem.readOperations().forEach(operation -> {
					if (tokenRequired) {
						operation.setSecurity(List.of(new SecurityRequirement().addList(BEARER_AUTH)));
					}
					CommonErrorResponses.addTo(operation, tokenRequired, adminOnly, openApi.getComponents());
				});
			});
		};
	}

	private static boolean isPublic(String path) {
		PathContainer pathContainer = PathContainer.parsePath(path);
		return PUBLIC_PATH_PATTERNS.stream().anyMatch(pattern -> pattern.matches(pathContainer));
	}

	private static Tag tag(String name, String description) {
		return new Tag().name(name).description(description);
	}
}

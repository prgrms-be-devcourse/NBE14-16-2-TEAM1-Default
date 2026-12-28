package com.linkproject.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

/** Swagger 문서(/v3/api-docs)에 공통 설정이 들어가는지 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SpringDocConfigTest.TestController.class)
class SpringDocConfigTest {

	@Autowired
	private MockMvc mockMvc;

	private ResultActions apiDocs() throws Exception {
		return mockMvc.perform(get("/v3/api-docs"));
	}

	@Test
	void 문서_제목은_서비스_이름이다() throws Exception {
		apiDocs().andExpect(jsonPath("$.info.title").value("링크서랍 API"));
	}

	@Test
	void 태그는_정한_순서대로_한_번씩만_나온다() throws Exception {
		apiDocs().andExpect(jsonPath("$.tags[*].name").value(Matchers.contains("Auth", "Member", "Collection", "Link",
			"Reminder", "Todo", "Agent", "Briefing", "Admin")));
	}

	@Test
	void Bearer_인증_스키마가_등록된다() throws Exception {
		apiDocs()
			.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
			.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
	}

	@Test
	void 토큰이_필요한_API에만_자물쇠가_표시된다() throws Exception {
		apiDocs()
			.andExpect(jsonPath("$.paths['/api/links'].post.security[0].bearerAuth").exists())
			.andExpect(jsonPath("$.paths['/api/links/{linkId}'].get.security[0].bearerAuth").exists())
			.andExpect(jsonPath("$.paths['/api/auth/signup'].post.security").doesNotExist())
			.andExpect(jsonPath("$.paths['/api/auth/login'].post.security").doesNotExist());
	}

	@Test
	void 토큰이_필요한_API에는_401과_403_응답이_붙는다() throws Exception {
		String responses = "$.paths['/api/links/{linkId}'].get.responses";

		apiDocs()
			.andExpect(jsonPath(responses + "['401'].$ref").value("#/components/responses/Unauthorized"))
			.andExpect(jsonPath(responses + "['403'].$ref").value("#/components/responses/MemberBlocked"))
			// 요청 본문이 없는 API에는 400을 붙이지 않는다
			.andExpect(jsonPath(responses + "['400']").doesNotExist());
	}

	@Test
	void 요청_본문이_있는_API에는_400_응답이_붙는다() throws Exception {
		apiDocs().andExpect(jsonPath("$.paths['/api/links'].post.responses['400'].$ref")
			.value("#/components/responses/InvalidInput"));
	}

	@Test
	void Controller에_직접_적은_응답은_바꾸지_않는다() throws Exception {
		String responses = "$.paths['/api/auth/login'].post.responses";

		apiDocs()
			.andExpect(jsonPath(responses + "['401'].description").value("이메일 또는 비밀번호가 틀림"))
			.andExpect(jsonPath(responses + "['400'].description").value("이메일이나 비밀번호가 비어 있음"))
			.andExpect(jsonPath("$.paths['/api/auth/signup'].post.responses['401']").doesNotExist());
	}

	@Test
	void 공통_에러_예시는_실제_응답과_같은_형식이다() throws Exception {
		String unauthorized = "$.components.responses.Unauthorized.content['application/json'].examples";

		apiDocs()
			.andExpect(jsonPath(unauthorized + "[*].value.code").value(Matchers.contains(40100, 40101, 40102)))
			.andExpect(jsonPath(unauthorized + "['40100 로그인이 필요합니다.'].value").value(Matchers.hasKey("content")))
			.andExpect(jsonPath("$.components.responses.InvalidInput.content['application/json']"
				+ ".examples[*].value.content.fieldErrors[0].reason").exists());
	}

	@Test
	void Controller에_직접_적은_상태에도_빠진_공통_예시를_추가한다() throws Exception {
		String responses = "$.paths['/test/declared-errors'].patch.responses";
		String json = ".content['application/json']";

		apiDocs()
			.andExpect(jsonPath(responses + "['400'].description").value("잘못된 URL"))
			.andExpect(jsonPath(responses + "['400']" + json + ".examples[*].value.code")
				.value(Matchers.contains(40030, 40000)))
			.andExpect(jsonPath(responses + "['400']" + json + ".examples['40030 올바른 URL이 아닙니다.']").exists())
			.andExpect(jsonPath(responses + "['403']" + json + ".examples[*].value.code")
				.value(Matchers.contains(40300, 40316, 40315)))
			// example과 examples는 함께 쓸 수 없다 (OpenAPI 규칙)
			.andExpect(jsonPath(responses + "['400']" + json).value(Matchers.not(Matchers.hasKey("example"))));
	}

	@Test
	void 공통_예시를_이미_적었으면_중복해서_추가하지_않는다() throws Exception {
		String badRequest = "$.paths['/api/auth/signup'].post.responses['400'].content['*/*']";

		apiDocs()
			.andExpect(jsonPath(badRequest + ".example.code").value(40000))
			.andExpect(jsonPath(badRequest + ".examples").doesNotExist());
	}

	@RestController
	static class TestController {

		@ApiResponse(responseCode = "400", description = "잘못된 URL",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(
				value = "{\"code\":40030,\"message\":\"올바른 URL이 아닙니다.\",\"content\":null}")))
		@ApiResponse(responseCode = "403", description = "권한 없음",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(
				value = "{\"code\":40300,\"message\":\"접근 권한이 없습니다.\",\"content\":null}")))
		@PatchMapping("/test/declared-errors")
		String declaredErrors(@RequestBody String body) {
			return body;
		}
	}
}

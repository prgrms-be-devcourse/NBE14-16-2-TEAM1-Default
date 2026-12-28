package com.linkproject.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.global.support.TestMembers;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.entity.Role;

/** /api/admin/** 은 관리자만 쓸 수 있는지 확인한다 (API 명세 1-5). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(AdminApiAccessTest.TestController.class)
class AdminApiAccessTest {

	private static final String ADMIN_API = "/api/admin/test";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Test
	void 관리자는_관리자_API를_쓸_수_있다() throws Exception {
		mockMvc.perform(get(ADMIN_API).with(testMembers.loginAs(testMembers.createAdmin())))
			.andExpect(status().isOk())
			.andExpect(content().string("ok"));
	}

	@Test
	void 일반_회원은_403이고_없는_주소여도_같다() throws Exception {
		Member member = testMembers.create();

		for (String path : new String[] {ADMIN_API, "/api/admin/not-exist"}) {
			mockMvc.perform(get(path).with(testMembers.loginAs(member)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value(40300));
		}
	}

	@Test
	void 토큰에_ADMIN이라고_적혀_있어도_DB의_역할이_USER면_403이다() throws Exception {
		String token = jwtTokenProvider.createAccessToken(testMembers.create().getId(), Role.ADMIN);

		mockMvc.perform(get(ADMIN_API).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40300));
	}

	@Test
	void 토큰이_없으면_401이다() throws Exception {
		mockMvc.perform(get(ADMIN_API))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
	}

	@Test
	void 정지된_일반_회원은_역할보다_정지를_먼저_알려준다() throws Exception {
		Member member = testMembers.create();
		ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);

		mockMvc.perform(get(ADMIN_API).with(testMembers.loginAs(member)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40315));
	}

	@Test
	void 관리자도_일반_회원_API를_쓸_수_있다() throws Exception {
		mockMvc.perform(get("/api/collections").with(testMembers.loginAs(testMembers.createAdmin())))
			.andExpect(status().isOk());
	}

	@Test
	void Swagger의_관리자_API에는_40300_예시가_함께_붙는다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.paths['/api/admin/test'].get.responses['403'].$ref")
				.value("#/components/responses/AdminOnly"))
			.andExpect(jsonPath("$.components.responses.AdminOnly.content['application/json'].examples[*].value.code")
				.value(Matchers.contains(40316, 40315, 40300)));
	}

	@RestController
	static class TestController {

		@GetMapping(ADMIN_API)
		String admin() {
			return "ok";
		}
	}
}

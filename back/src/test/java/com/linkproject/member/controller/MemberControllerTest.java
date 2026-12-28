package com.linkproject.member.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.support.TestMembers;
import com.linkproject.member.entity.Member;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MemberControllerTest {

	private static final String ME = "/api/members/me";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	private Member member;

	@BeforeEach
	void setUp() {
		member = testMembers.create("토마토");
	}

	@Test
	void 내_정보를_조회한다() throws Exception {
		testMembers.create("다른이");

		mockMvc.perform(get(ME).with(testMembers.loginAs(member)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.memberId").value(member.getId()))
			.andExpect(jsonPath("$.content.email").value(member.getEmail()))
			.andExpect(jsonPath("$.content.nickname").value("토마토"))
			.andExpect(jsonPath("$.content.profileImage").value(Matchers.nullValue()))
			.andExpect(jsonPath("$.content.role").value("USER"))
			.andExpect(jsonPath("$.content.emailNotificationEnabled").value(true))
			.andExpect(jsonPath("$.content.isSocial").value(false))
			.andExpect(jsonPath("$.content.createdAt").value(Matchers.endsWith("+09:00")))
			// 비밀번호처럼 명세에 없는 값은 나가지 않는다
			.andExpect(jsonPath("$.content.length()").value(8));
	}

	@Test
	void 관리자는_ADMIN이고_비밀번호가_없는_회원은_소셜_회원이다() throws Exception {
		Member admin = testMembers.createAdmin();
		ReflectionTestUtils.setField(admin, "password", null);

		mockMvc.perform(get(ME).with(testMembers.loginAs(admin)))
			.andExpect(jsonPath("$.content.role").value("ADMIN"))
			.andExpect(jsonPath("$.content.isSocial").value(true));
	}

	private ResultActions patchMe(String body) throws Exception {
		return mockMvc.perform(patch(ME).with(testMembers.loginAs(member))
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 닉네임을_바꾸면_바뀐_내_정보를_돌려준다() throws Exception {
		testMembers.create("방울토마토"); // 다른 회원과 같은 닉네임도 쓸 수 있다

		patchMe("{\"nickname\":\"방울토마토\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.nickname").value("방울토마토"))
			.andExpect(jsonPath("$.content.length()").value(8));
		mockMvc.perform(get(ME).with(testMembers.loginAs(member)))
			.andExpect(jsonPath("$.content.nickname").value("방울토마토"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"nickname\":null}"})
	void 닉네임을_보내지_않으면_그대로_둔다(String body) throws Exception {
		patchMe(body)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.nickname").value("토마토"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "가", "열한글자가넘는닉네임이다", "토마토!", "토 마토"})
	void 닉네임이_규칙에_맞지_않으면_400이고_바꾸지_않는다(String nickname) throws Exception {
		patchMe("{\"nickname\":\"" + nickname + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[*].field").value(Matchers.contains("nickname")));
		mockMvc.perform(get(ME).with(testMembers.loginAs(member)))
			.andExpect(jsonPath("$.content.nickname").value("토마토"));
	}

	@Test
	void 토큰이_없으면_401이다() throws Exception {
		mockMvc.perform(get(ME))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
	}

	@Test
	void Swagger의_응답_필드는_실제_응답과_같다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.components.schemas.MemberResponse.properties.keys()")
				.value(Matchers.containsInAnyOrder("memberId", "email", "nickname", "profileImage", "role",
					"emailNotificationEnabled", "isSocial", "createdAt")));
	}
}

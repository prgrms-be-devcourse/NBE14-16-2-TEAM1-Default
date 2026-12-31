package com.linkproject.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.support.TestMembers;
import com.linkproject.global.token.SignedTokenProvider;
import com.linkproject.global.token.SignedTokenPurpose;
import com.linkproject.member.entity.Member;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmailUnsubscribeControllerTest {

	private static final String URL = "/api/email-unsubscribe";
	private static final long UNKNOWN_MEMBER_ID = 999_999L;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private SignedTokenProvider signedTokenProvider;

	private Member member;

	@BeforeEach
	void setUp() {
		member = testMembers.create();
	}

	private static MockHttpServletRequestBuilder request(String body) {
		return post(URL).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private MockHttpServletRequestBuilder requestFor(Long memberId) {
		String token = signedTokenProvider.create(SignedTokenPurpose.UNSUBSCRIBE, memberId);
		return request("{\"token\":\"" + token + "\"}");
	}

	private void assertInvalidToken(ResultActions result) throws Exception {
		result.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40018))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()));
		assertThat(member.isEmailNotificationEnabled()).isTrue();
	}

	@Test
	void 로그인하지_않고_그_회원의_이메일_알림만_끄며_다시_눌러도_성공이다() throws Exception {
		Member other = testMembers.create();

		for (int count = 0; count < 2; count++) {
			mockMvc.perform(requestFor(member.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value(200))
				.andExpect(jsonPath("$.content").value(Matchers.nullValue()));
			assertThat(member.isEmailNotificationEnabled()).isFalse();
		}
		assertThat(other.isEmailNotificationEnabled()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"token\":\"not-a-token\"}"})
	void 토큰이_없거나_틀리면_40018이다(String body) throws Exception {
		assertInvalidToken(mockMvc.perform(request(body)));
	}

	@Test
	void 토큰의_회원이_없으면_40018이다() throws Exception {
		assertInvalidToken(mockMvc.perform(requestFor(UNKNOWN_MEMBER_ID)));
	}
}

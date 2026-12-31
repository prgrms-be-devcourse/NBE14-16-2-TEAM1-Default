package com.linkproject.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.service.AuthService;
import com.linkproject.auth.service.RefreshTokenService;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.support.TestMembers;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.service.MemberService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MemberControllerTest {

	private static final String ME = "/api/members/me";
	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "Passw0rd!";
	private static final String NEW_PASSWORD = "NewPassw0rd!";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private MemberService memberService;

	@Autowired
	private AuthService authService;

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private CollectionService collectionService;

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
	void 이메일_알림을_끄고_다시_켠다() throws Exception {
		for (boolean enabled : new boolean[] {false, true}) {
			patchMe("{\"emailNotificationEnabled\":" + enabled + "}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.emailNotificationEnabled").value(enabled))
				.andExpect(jsonPath("$.content.nickname").value("토마토"));
		}
	}

	@Test
	void 이메일_알림을_보내지_않으면_꺼_둔_그대로다() throws Exception {
		patchMe("{\"emailNotificationEnabled\":false}");

		patchMe("{\"nickname\":\"방울토마토\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.emailNotificationEnabled").value(false));
	}

	private ResultActions changePassword(Member target, String currentPassword, String newPassword) throws Exception {
		return mockMvc.perform(put(ME + "/password").with(testMembers.loginAs(target))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(currentPassword, newPassword)));
	}

	private Member signup() {
		return memberService.findById(memberService.signup(EMAIL, PASSWORD, "링크왕")).orElseThrow();
	}

	@Test
	void 비밀번호를_바꾸면_모든_기기의_토큰을_지우고_쿠키를_만료시킨다() throws Exception {
		Member target = signup();
		String phone = authService.login(EMAIL, PASSWORD).refreshToken();
		String laptop = authService.login(EMAIL, PASSWORD).refreshToken();
		String other = refreshTokenService.issue(member);

		changePassword(target, PASSWORD, NEW_PASSWORD)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.allOf(Matchers.startsWith("refreshToken=;"),
				Matchers.containsString("Path=/api/auth;"), Matchers.containsString("Max-Age=0;"),
				Matchers.containsString("HttpOnly"), Matchers.containsString("Secure"))));

		for (String token : new String[] {phone, laptop}) {
			assertThatThrownBy(() -> authService.refresh(token))
				.extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
		}
		assertThatThrownBy(() -> authService.login(EMAIL, PASSWORD))
			.extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
		assertThat(authService.login(EMAIL, NEW_PASSWORD).accessToken()).isNotBlank();
		// 다른 회원의 토큰은 그대로다
		assertThat(authService.refresh(other).refreshToken()).isNotBlank();
	}

	@ParameterizedTest
	@CsvSource({
		"WrongPass1!, NewPassw0rd!, 40010",
		"wrong, Passw0rd!, 40010",
		"Passw0rd!, Passw0rd!, 40011",
		"Passw0rd!, short, 40000",
		"'', NewPassw0rd!, 40000"
	})
	void 비밀번호를_바꿀_수_없으면_400이고_로그인도_유지된다(String current, String next, int code) throws Exception {
		Member target = signup();
		String token = authService.login(EMAIL, PASSWORD).refreshToken();

		changePassword(target, current, next)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

		assertThat(authService.refresh(token).refreshToken()).isNotBlank();
		assertThat(authService.login(EMAIL, PASSWORD).accessToken()).isNotBlank();
	}

	@Test
	void 소셜_회원은_비밀번호를_바꿀_수_없다() throws Exception {
		ReflectionTestUtils.setField(member, "password", null);

		changePassword(member, PASSWORD, NEW_PASSWORD)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40310));
	}

	@Test
	void Swagger의_비밀번호_변경에는_직접_적은_예시와_공통_예시가_함께_나온다() throws Exception {
		String responses = "$.paths['/api/members/me/password'].put.responses";
		String codes = ".content['application/json'].examples[*].value.code";

		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath(responses + "['400']" + codes).value(Matchers.containsInAnyOrder(40010, 40011, 40000)))
			.andExpect(jsonPath(responses + "['403']" + codes).value(Matchers.containsInAnyOrder(40310, 40316, 40315)));
	}

	private ResultActions withdraw(Member target, String body) throws Exception {
		MockHttpServletRequestBuilder request = post(ME + "/withdrawal").with(testMembers.loginAs(target));
		return mockMvc.perform(body == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 탈퇴하면_시각만_기록하고_로그인을_모두_끊는다() throws Exception {
		Member target = signup();
		String phone = authService.login(EMAIL, PASSWORD).refreshToken();
		String other = refreshTokenService.issue(member);

		withdraw(target, "{\"password\":\"" + PASSWORD + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, Matchers.allOf(Matchers.startsWith("refreshToken=;"),
				Matchers.containsString("Path=/api/auth;"), Matchers.containsString("Max-Age=0;"))));

		assertThat(target.getWithdrawnAt()).isNotNull();
		assertThat(target.getStatus()).isEqualTo(MemberStatus.ACTIVE);
		assertThat(collectionService.getDefaultCollection(target.getId())).isNotNull();
		// 이전 Access Token도 바로 막힌다
		mockMvc.perform(get(ME).with(testMembers.loginAs(target)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40316));
		assertThatThrownBy(() -> authService.refresh(phone))
			.extracting("errorCode").isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThatThrownBy(() -> authService.login(EMAIL, PASSWORD))
			.extracting("errorCode").isEqualTo(AuthErrorCode.WITHDRAWAL_PENDING);
		assertThat(authService.refresh(other).refreshToken()).isNotBlank();
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", quoteCharacter = '\'', value = {
		"'{\"password\":\"WrongPass1!\"}', 40010",
		"'{\"password\":\" \"}', 40000",
		"'{}', 40000",
		"null, 40000"
	})
	void 이메일_회원은_비밀번호가_틀리거나_없으면_탈퇴할_수_없다(String body, int code) throws Exception {
		Member target = signup();
		String token = authService.login(EMAIL, PASSWORD).refreshToken();

		withdraw(target, body)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

		assertThat(target.isWithdrawn()).isFalse();
		assertThat(authService.refresh(token).refreshToken()).isNotBlank();
	}

	@Test
	void 비밀번호를_보내지_않으면_어느_값이_잘못됐는지_알려_준다() throws Exception {
		withdraw(signup(), "{}")
			.andExpect(jsonPath("$.content.fieldErrors[0].field").value("password"))
			.andExpect(jsonPath("$.content.fieldErrors[0].reason").value("비밀번호를 입력해 주세요."));
	}

	@Test
	void 소셜_회원은_본문_없이_탈퇴한다() throws Exception {
		ReflectionTestUtils.setField(member, "password", null);

		withdraw(member, null).andExpect(status().isOk());

		assertThat(member.isWithdrawn()).isTrue();
	}

	@Test
	void 관리자는_탈퇴할_수_없다() throws Exception {
		Member admin = testMembers.createAdmin();

		withdraw(admin, "{\"password\":\"WrongPass1!\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40013));

		assertThat(admin.isWithdrawn()).isFalse();
	}

	@Test
	void Swagger의_탈퇴에는_직접_적은_예시와_공통_예시가_함께_나온다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.paths['/api/members/me/withdrawal'].post.responses['400']"
				+ ".content['application/json'].examples[*].value.code")
				.value(Matchers.containsInAnyOrder(40010, 40013, 40000)));
	}

	@Test
	void 토큰이_없으면_401이다() throws Exception {
		for (RequestBuilder request : new RequestBuilder[] {get(ME), patch(ME), put(ME + "/password"),
			post(ME + "/withdrawal")}) {
			mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40100));
		}
	}

	@Test
	void Swagger의_응답_필드는_실제_응답과_같다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.components.schemas.MemberResponse.properties.keys()")
				.value(Matchers.containsInAnyOrder("memberId", "email", "nickname", "profileImage", "role",
					"emailNotificationEnabled", "isSocial", "createdAt")));
	}
}

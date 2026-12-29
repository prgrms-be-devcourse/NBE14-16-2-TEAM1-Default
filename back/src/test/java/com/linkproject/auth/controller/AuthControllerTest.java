package com.linkproject.auth.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.service.MemberService;

import jakarta.servlet.http.Cookie;

/** 회원가입(#11)과 로그인(#12) API의 응답 형식을 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private MemberService memberService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	private ResultActions signup(String email, String password, String nickname) throws Exception {
		String body = """
			{"email":"%s","password":"%s","nickname":"%s"}
			""".formatted(email, password, nickname);
		return mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions login(String email, String password) throws Exception {
		String body = """
			{"email":"%s","password":"%s"}
			""".formatted(email, password);
		return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 가입에_성공하면_201과_회원_ID를_돌려준다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.message").value(Matchers.nullValue()))
			.andExpect(jsonPath("$.content.memberId").isNumber());
	}

	@Test
	void 이메일_앞뒤_공백은_지우고_가입한다() throws Exception {
		signup(" user@example.com ", "Password1!", "링크왕").andExpect(status().isCreated());

		login("user@example.com", "Password1!").andExpect(status().isOk());
	}

	@Test
	void 이미_가입된_이메일이면_409_DUPLICATE_EMAIL이다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");

		signup("USER@example.com", "Password1!", "다른이")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40910))
			.andExpect(jsonPath("$.message").value("이미 사용 중인 이메일입니다."))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()));
	}

	@Test
	void 입력값이_규칙에_맞지_않으면_400_INVALID_INPUT과_fieldErrors다() throws Exception {
		signup("not-an-email", "short", "링크!")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[*].field",
				Matchers.containsInAnyOrder("email", "password", "nickname")));
	}

	@Test
	void 로그인에_성공하면_200과_accessToken을_돌려준다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");

		login("user@example.com", "Password1!")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.accessToken").isNotEmpty());
	}

	@Test
	void 로그인하면_Refresh_Token을_본문이_아니라_쿠키로_보낸다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");

		login("user@example.com", "Password1!")
			.andExpect(cookie().value("refreshToken", Matchers.not(Matchers.emptyString())))
			.andExpect(cookie().httpOnly("refreshToken", true))
			.andExpect(cookie().secure("refreshToken", true))
			.andExpect(cookie().sameSite("refreshToken", "Strict"))
			.andExpect(cookie().path("refreshToken", "/api/auth"))
			.andExpect(cookie().maxAge("refreshToken", 7 * 24 * 60 * 60))
			.andExpect(jsonPath("$.content.refreshToken").doesNotExist());
	}

	@Test
	void 재발급하면_accessToken과_쿠키를_새로_준다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");
		Cookie old = login("user@example.com", "Password1!").andReturn().getResponse().getCookie("refreshToken");

		// Access Token이 만료된 뒤 부르는 API라 잘못된 Authorization 헤더가 와도 막지 않는다
		mockMvc.perform(post("/api/auth/refresh").cookie(old).header("Authorization", "Bearer expired"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content.accessToken").isNotEmpty())
			.andExpect(cookie().value("refreshToken", Matchers.not(old.getValue())))
			.andExpect(cookie().httpOnly("refreshToken", true));

		mockMvc.perform(post("/api/auth/refresh").cookie(old))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40117));
	}

	@Test
	void 쿠키_없이_재발급하면_401_INVALID_REFRESH_TOKEN이다() throws Exception {
		mockMvc.perform(post("/api/auth/refresh"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40116))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()))
			.andExpect(cookie().doesNotExist("refreshToken"));
	}

	@Test
	void 탈퇴한_회원이_복구하면_accessToken과_쿠키를_준다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");
		Long memberId = memberRepository.findByEmail("user@example.com").orElseThrow().getId();
		memberService.withdraw(memberId, "Password1!");
		login("user@example.com", "Password1!").andExpect(jsonPath("$.code").value(40316));

		restore("user@example.com", "Password1!")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.accessToken").isNotEmpty())
			.andExpect(cookie().httpOnly("refreshToken", true));

		restore("user@example.com", "Password1!")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40014))
			.andExpect(cookie().doesNotExist("refreshToken"));
	}

	@Test
	void 복구_입력값이_비어_있으면_400이다() throws Exception {
		restore("", "")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
	}

	private ResultActions restore(String email, String password) throws Exception {
		return mockMvc.perform(post("/api/auth/restore").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
	}

	@Test
	void 로그아웃하면_쿠키를_만료시키고_그_토큰으로_재발급할_수_없다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");
		Cookie phone = login("user@example.com", "Password1!").andReturn().getResponse().getCookie("refreshToken");
		Cookie laptop = login("user@example.com", "Password1!").andReturn().getResponse().getCookie("refreshToken");

		// Access Token이 만료된 뒤에도 로그아웃할 수 있다
		mockMvc.perform(post("/api/auth/logout").cookie(phone).header("Authorization", "Bearer expired"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(200))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()))
			.andExpect(cookie().value("refreshToken", ""))
			.andExpect(cookie().maxAge("refreshToken", 0))
			.andExpect(cookie().path("refreshToken", "/api/auth"));

		mockMvc.perform(post("/api/auth/refresh").cookie(phone))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40116));
		mockMvc.perform(post("/api/auth/refresh").cookie(laptop)).andExpect(status().isOk());
	}

	@Test
	void 쿠키_없이_로그아웃해도_200이다() throws Exception {
		mockMvc.perform(post("/api/auth/logout"))
			.andExpect(status().isOk())
			.andExpect(cookie().maxAge("refreshToken", 0));
	}

	@Test
	void Swagger의_로그아웃에는_자물쇠와_401이_없다() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['200']").exists())
			.andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['401']").doesNotExist())
			.andExpect(jsonPath("$.paths['/api/auth/logout'].post.security").doesNotExist());
	}

	@Test
	void 비밀번호가_틀리면_401_INVALID_CREDENTIALS다() throws Exception {
		signup("user@example.com", "Password1!", "링크왕");

		// 가입 규칙에 맞지 않는 짧은 비밀번호도 400이 아니라 401이다
		login("user@example.com", "short")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40115))
			.andExpect(cookie().doesNotExist("refreshToken"))
			.andExpect(jsonPath("$.content").value(Matchers.nullValue()));
	}

	@Test
	void 로그인_입력값이_비어_있으면_400과_fieldErrors다() throws Exception {
		login("", "")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.content.fieldErrors[*].field",
				Matchers.containsInAnyOrder("email", "password")));
	}

	@Test
	void Swagger_성공_응답에_schema가_나온다() throws Exception {
		String schema = ".content['*/*'].schema";

		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.paths['/api/auth/signup'].post.responses['201']" + schema).exists())
			.andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['200']" + schema).exists())
			.andExpect(jsonPath("$.components.schemas.SignupResponse.properties.memberId").exists())
			.andExpect(jsonPath("$.components.schemas.LoginResponse.properties.accessToken").exists());
	}
}

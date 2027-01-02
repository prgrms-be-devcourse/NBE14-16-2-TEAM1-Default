package com.linkproject.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.auth.social.FakeSocialServer;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.entity.SocialProvider;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.repository.SocialAccountRepository;
import com.linkproject.member.service.MemberService;

import jakarta.servlet.http.Cookie;

@SpringBootTest(properties = "cors.allowed-origins=https://front.example,http://localhost:3000")
@AutoConfigureMockMvc
class SocialLoginControllerTest {

	private static final FakeSocialServer SERVER = new FakeSocialServer();
	private static final String KAKAO = "/api/auth/oauth2/kakao";
	private static final String FRONT = "https://front.example/oauth/callback";
	private static final String STATE = "state-value";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private SocialAccountRepository socialAccountRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		SERVER.register(registry);
	}

	@AfterAll
	static void stop() {
		SERVER.stop();
	}

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAllInBatch();
		socialAccountRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 시작하면_state를_쿠키에_담고_소셜_로그인_페이지로_보낸다() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(get(KAKAO))
			.andExpect(status().isFound())
			.andExpect(cookie().httpOnly("oauthState", true))
			.andExpect(cookie().secure("oauthState", true))
			.andExpect(cookie().sameSite("oauthState", "Lax"))
			.andExpect(cookie().maxAge("oauthState", 600))
			.andReturn().getResponse();

		String state = response.getCookie("oauthState").getValue();
		assertThat(state).hasSizeGreaterThanOrEqualTo(43);
		assertThat(response.getRedirectedUrl()).startsWith("https://kauth.kakao.com/").contains("state=" + state);
		assertThat(mockMvc.perform(get(KAKAO)).andReturn().getResponse().getCookie("oauthState").getValue())
			.isNotEqualTo(state);
	}

	@Test
	void 처음이면_회원과_소셜_계정과_기본_서랍을_만들고_로그인한다() throws Exception {
		Cookie refreshToken = callback(kakaoUser("1", "New@Example.com", "토마토 🍅"))
			.andExpect(redirectedUrl(FRONT))
			.andExpect(cookie().sameSite("refreshToken", "Strict"))
			.andExpect(cookie().maxAge("oauthState", 0))
			.andReturn().getResponse().getCookie("refreshToken");

		Member member = memberService.findSocialMember(SocialProvider.KAKAO, "1").orElseThrow();
		assertThat(member.getEmail()).isEqualTo("new@example.com");
		assertThat(member.getNickname()).isEqualTo("토마토");
		assertThat(member.getPassword()).isNull();
		assertThat(member.getLastLoginAt()).isNotNull();
		assertThat(collectionRepository.count()).isEqualTo(1);
		mockMvc.perform(post("/api/auth/refresh").cookie(refreshToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content.accessToken").isNotEmpty());
	}

	@Test
	void 두_번째부터는_이메일이_바뀌거나_없어도_같은_회원이다() throws Exception {
		callback(kakaoUser("1", "a@example.com", "토마토"));

		callback(kakaoUser("1", "changed@example.com", "새이름")).andExpect(redirectedUrl(FRONT));
		SERVER.addUser("no-email", "{\"id\":1}");
		callback("no-email").andExpect(redirectedUrl(FRONT));

		assertThat(memberRepository.count()).isEqualTo(1);
		Member member = memberRepository.findAll().getFirst();
		assertThat(member.getEmail()).isEqualTo("a@example.com");
		assertThat(member.getNickname()).isEqualTo("토마토");
	}

	@Test
	void 이메일이_없거나_너무_길면_가입시키지_않는다() throws Exception {
		SERVER.addUser("no-email", "{\"id\":1}");
		assertFails(callback("no-email"), 40019);
		assertFails(callback(kakaoUser("1", "a".repeat(90) + "@example.com", "토마토")), 40019);

		assertThat(memberRepository.count()).isZero();
	}

	@Test
	void 같은_이메일의_회원이_있으면_계정을_합치지_않는다() throws Exception {
		memberService.signup("user@example.com", "Password1!", "링크왕");

		assertFails(callback(kakaoUser("1", "USER@example.com", "토마토")), 40910);

		assertThat(socialAccountRepository.count()).isZero();
	}

	@Test
	void state가_다르거나_취소했거나_소셜_서비스가_거부하면_40118이다() throws Exception {
		String code = kakaoUser("1", "a@example.com", "토마토");

		assertFails(mockMvc.perform(get(KAKAO + "/callback").param("code", code).param("state", STATE)), 40118);
		assertFails(mockMvc.perform(get(KAKAO + "/callback").param("code", code).param("state", "other")
			.cookie(new Cookie("oauthState", STATE))), 40118);
		assertFails(mockMvc.perform(get(KAKAO + "/callback").param("code", code)
			.cookie(new Cookie("oauthState", STATE))), 40118);
		assertFails(mockMvc.perform(get(KAKAO + "/callback").param("error", "access_denied").param("state", STATE)
			.cookie(new Cookie("oauthState", STATE))), 40118);
		assertFails(callback("wrong-code"), 40118);

		assertThat(memberRepository.count()).isZero();
	}

	@Test
	void 탈퇴_30일_지남_탈퇴_유예_정지_순서로_확인한다() throws Exception {
		String code = kakaoUser("1", "a@example.com", "토마토");
		callback(code);
		refreshTokenRepository.deleteAllInBatch();

		change("status", MemberStatus.SUSPENDED);
		assertFails(callback(code), 40315);
		change("withdrawnAt", LocalDateTime.now().minusDays(1));
		assertFails(callback(code), 40316);
		change("withdrawnAt", LocalDateTime.now().minusDays(30));
		assertFails(callback(code), 40014);

		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 처음_가입하는_요청이_동시에_와도_회원은_하나고_둘_다_로그인된다() throws Exception {
		String code = kakaoUser("1", "a@example.com", "토마토");
		CyclicBarrier barrier = new CyclicBarrier(2);
		Callable<String> request = () -> {
			barrier.await();
			return callback(code).andReturn().getResponse().getRedirectedUrl();
		};

		List<String> locations = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (Future<String> future : executor.invokeAll(List.of(request, request))) {
				locations.add(future.get());
			}
		}

		assertThat(locations).containsExactly(FRONT, FRONT);
		assertThat(memberRepository.count()).isEqualTo(1);
		assertThat(collectionRepository.count()).isEqualTo(1);
	}

	@Test
	void 지원하지_않는_소셜_서비스는_INVALID_TYPE이다() throws Exception {
		for (String path : new String[] {"/naver", "/KAKAO", "/naver/callback"}) {
			mockMvc.perform(get("/api/auth/oauth2" + path))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(40001));
		}
	}

	@Test
	void Swagger에_302와_에러_코드가_나오고_200은_없다() throws Exception {
		String callback = "$.paths['/api/auth/oauth2/{provider}/callback'].get";
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(jsonPath("$.paths['/api/auth/oauth2/{provider}'].get.responses.keys()")
				.value(Matchers.containsInAnyOrder("302", "400")))
			.andExpect(jsonPath(callback + ".responses.keys()").value(Matchers.containsInAnyOrder("302", "400")))
			.andExpect(jsonPath(callback + ".security").doesNotExist())
			.andExpect(jsonPath(callback + ".description").value(Matchers.stringContainsInOrder(
				"40019", "40910", "40118", "40014", "40316", "40315")));
	}

	private ResultActions callback(String code) throws Exception {
		return mockMvc.perform(get(KAKAO + "/callback").param("code", code).param("state", STATE)
			.cookie(new Cookie("oauthState", STATE)));
	}

	private static void assertFails(ResultActions result, int code) throws Exception {
		result.andExpect(redirectedUrl(FRONT + "?error=" + code))
			.andExpect(cookie().doesNotExist("refreshToken"))
			.andExpect(cookie().maxAge("oauthState", 0));
	}

	/** 카카오 사용자를 등록하고 그 사용자로 로그인할 인가 코드를 돌려준다. */
	private static String kakaoUser(String id, String email, String nickname) {
		String code = "code-" + id;
		SERVER.addUser(code, """
			{"id":%s,"kakao_account":{"email":"%s","is_email_valid":true,"is_email_verified":true,
			"profile":{"nickname":"%s"}}}""".formatted(id, email, nickname));
		return code;
	}

	private void change(String field, Object value) {
		Member member = memberRepository.findAll().getFirst();
		ReflectionTestUtils.setField(member, field, value);
		memberRepository.save(member);
	}
}

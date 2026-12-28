package com.linkproject.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.ExceptionTranslationFilter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.entity.Role;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #12 완료 조건: 토큰으로 회원 ID가 들어옴, 토큰 없음·만료·위조 401, 정지 회원 403, 공개 API는 토큰 없이 열림. */
@SpringBootTest(properties = "jwt.secret=" + JwtAuthenticationFilterTest.SECRET)
@AutoConfigureMockMvc
@Transactional
@Import(JwtAuthenticationFilterTest.TestController.class)
class JwtAuthenticationFilterTest {

	static final String SECRET = "test-secret-0123456789abcdef0123456789";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Autowired
	private SecurityFilterChain securityFilterChain;

	private Member member;
	private String token;

	@BeforeEach
	void setUp() {
		member = memberRepository.saveAndFlush(Member.create("user@example.com", "{bcrypt}hash", "링크왕"));
		token = jwtTokenProvider.createAccessToken(member.getId(), member.getRole());
	}

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	private ResultActions callWith(String authorization) throws Exception {
		return mockMvc.perform(get("/test/jwt/me").header("Authorization", authorization));
	}

	private void expectFail(ResultActions result, int httpStatus, int code) throws Exception {
		result.andExpect(status().is(httpStatus))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	private String expiredToken() {
		Clock past = Clock.offset(Clock.systemUTC(), Duration.ofMinutes(-31));
		return new JwtTokenProvider(JwtConfig.resolveKey(SECRET, false), past)
			.createAccessToken(member.getId(), member.getRole());
	}

	@Test
	void 유효한_토큰이면_LoginMember에_회원_ID와_역할이_들어온다() throws Exception {
		callWith("Bearer " + token)
			.andExpect(status().isOk())
			.andExpect(content().string(member.getId() + " USER"));
	}

	@Test
	void 토큰이_없거나_Bearer가_아니면_40100이다() throws Exception {
		expectFail(mockMvc.perform(get("/test/jwt/me")), 401, 40100);
		expectFail(callWith("Basic dXNlcjpwYXNz"), 401, 40100);
	}

	@Test
	void 만료된_토큰은_40101이다() throws Exception {
		expectFail(callWith("Bearer " + expiredToken()), 401, 40101);
	}

	@Test
	void 위조됐거나_형식이_틀린_토큰은_40102다() throws Exception {
		String forged = new JwtTokenProvider(JwtConfig.resolveKey("", true), Clock.systemUTC())
			.createAccessToken(member.getId(), Role.ADMIN);

		expectFail(callWith("Bearer " + forged), 401, 40102);
		expectFail(callWith("Bearer not-a-jwt"), 401, 40102);
		expectFail(callWith("Bearer "), 401, 40102);
	}

	@Test
	void 정지_회원은_토큰이_유효해도_40315다() throws Exception {
		ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);

		expectFail(callWith("Bearer " + token), 403, 40315);
	}

	@Test
	void 탈퇴_유예_회원은_정지됐어도_40316이다() throws Exception {
		ReflectionTestUtils.setField(member, "withdrawnAt", LocalDateTime.now());
		expectFail(callWith("Bearer " + token), 403, 40316);

		ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);
		expectFail(callWith("Bearer " + token), 403, 40316);
	}

	@Test
	void 없는_회원의_토큰은_40102다() throws Exception {
		String unknown = jwtTokenProvider.createAccessToken(999_999L, Role.USER);
		expectFail(callWith("Bearer " + unknown), 401, 40102);
	}

	@Test
	void 역할은_토큰이_아니라_DB를_따른다() throws Exception {
		String adminClaim = jwtTokenProvider.createAccessToken(member.getId(), Role.ADMIN);

		callWith("Bearer " + adminClaim)
			.andExpect(status().isOk())
			.andExpect(content().string(member.getId() + " USER"));
	}

	@Test
	void 공개_API는_만료된_토큰이_함께_와도_막지_않는다() throws Exception {
		// 401이지만 토큰 때문이 아니라 없는 계정이라서(40115) 난 응답이다
		expectFail(mockMvc.perform(post("/api/auth/login")
			.header("Authorization", "Bearer " + expiredToken())
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"none@example.com\",\"password\":\"Password1!\"}")), 401, 40115);
		mockMvc.perform(get("/v3/api-docs").header("Authorization", "Bearer " + expiredToken()))
			.andExpect(status().isOk());
	}

	@Test
	void 필터에서_권한이_부족하면_40300_공통_응답이다() throws Exception {
		// 역할로 막는 API가 아직 없어 Security의 예외 처리 필터를 직접 부른다
		AuthMember login = new AuthMember(member.getId(), Role.USER);
		SecurityContextHolder.getContext().setAuthentication(
			UsernamePasswordAuthenticationToken.authenticated(login, null, login.authorities()));
		ExceptionTranslationFilter filter = securityFilterChain.getFilters().stream()
			.filter(ExceptionTranslationFilter.class::isInstance)
			.map(ExceptionTranslationFilter.class::cast)
			.findFirst().orElseThrow();
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(new MockHttpServletRequest(), response, (req, res) -> {
			throw new AccessDeniedException("권한 없음");
		});

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("\"code\":40300");
	}

	@RestController
	static class TestController {

		@GetMapping("/test/jwt/me")
		String me(@LoginMember AuthMember member) {
			return member.memberId() + " " + member.role();
		}
	}
}

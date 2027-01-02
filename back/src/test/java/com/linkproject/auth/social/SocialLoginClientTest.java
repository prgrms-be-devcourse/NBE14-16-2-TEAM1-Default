package com.linkproject.auth.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.SocialProvider;

@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class SocialLoginClientTest {

	private static final FakeSocialServer SERVER = new FakeSocialServer();

	@Autowired
	private SocialLoginClient client;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		SERVER.register(registry);
	}

	@AfterAll
	static void stop() {
		SERVER.stop();
	}

	@Test
	void 소셜_로그인_페이지_주소에_콜백_주소와_state를_넣는다() {
		assertThat(client.getAuthorizeUri(SocialProvider.KAKAO, "abc"))
			.hasToString("https://kauth.kakao.com/oauth/authorize?response_type=code&client_id=kakao-id"
				+ "&redirect_uri=http%3A%2F%2Flocalhost%3A8080%2Fapi%2Fauth%2Foauth2%2Fkakao%2Fcallback&state=abc");
		assertThat(client.getAuthorizeUri(SocialProvider.GOOGLE, "abc").toString())
			.startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
			.endsWith("&state=abc&scope=openid%20email%20profile");
	}

	@Test
	void 카카오_사용자_정보를_가져온다() {
		SERVER.addUser("kakao", """
			{"id":1234567890123,"kakao_account":{"email":"kakao@example.com","is_email_valid":true,
			"is_email_verified":true,"profile":{"nickname":"춘식이"}}}""");

		assertThat(client.getUser(SocialProvider.KAKAO, "kakao")).isEqualTo(
			new SocialUser(SocialProvider.KAKAO, "1234567890123", "kakao@example.com", "춘식이"));
		assertThat(SERVER.getLastTokenRequest()).contains("grant_type=authorization_code", "client_id=kakao-id",
			"client_secret=kakao-secret", "%2Fkakao%2Fcallback");
	}

	@ParameterizedTest
	@ValueSource(strings = {"true", "\"true\""})
	void 구글_사용자_정보를_가져온다(String verified) {
		SERVER.addUser("google", "{\"sub\":\"9\",\"email\":\"g@example.com\",\"email_verified\":" + verified
			+ ",\"name\":\"Tomato\"}");

		assertThat(client.getUser(SocialProvider.GOOGLE, "google"))
			.isEqualTo(new SocialUser(SocialProvider.GOOGLE, "9", "g@example.com", "Tomato"));
	}

	@Test
	void 이메일이_없거나_인증되지_않았으면_null이다() {
		SERVER.addUser("none", "{\"id\":1}");
		SERVER.addUser("invalid", """
			{"id":1,"kakao_account":{"email":"a@example.com","is_email_valid":false,"is_email_verified":true}}""");
		SERVER.addUser("unverified", """
			{"id":1,"kakao_account":{"email":"a@example.com","is_email_valid":true,"is_email_verified":false}}""");
		SERVER.addUser("google-unverified", """
			{"sub":"1","email":"a@example.com","email_verified":false}""");

		for (String code : new String[] {"none", "invalid", "unverified"}) {
			assertThat(client.getUser(SocialProvider.KAKAO, code).email()).isNull();
		}
		assertThat(client.getUser(SocialProvider.GOOGLE, "google-unverified").email()).isNull();
	}

	@Test
	void 토큰을_받지_못하거나_회원_번호가_없거나_JSON이_아니면_SOCIAL_AUTH_FAILED다() {
		SERVER.addUser("no-id", "{}");
		SERVER.addUser("broken", "<html>");

		for (String code : new String[] {"expired", "no-id", "broken"}) {
			assertAuthFailed(client, code);
		}
	}

	@Test
	void 로그에는_상태_코드와_error만_남고_인가_코드는_남지_않는다(CapturedOutput output) {
		SERVER.addUser("secret-broken-code", "secret-broken-code");

		assertAuthFailed(client, "secret-expired-code");
		assertAuthFailed(client, "secret-broken-code");

		assertThat(output).contains("HTTP 400, error=invalid_grant").doesNotContain("secret-");
	}

	@Test
	void 소셜_서비스에_연결하지_못하거나_키가_없으면_SOCIAL_AUTH_FAILED다() {
		assertAuthFailed(new SocialLoginClient(properties("http://localhost:8080", "id", "secret")), "code");
		assertAuthFailed(new SocialLoginClient(properties("", "", "")), "code");
		assertAuthFailed(new SocialLoginClient(properties("http://localhost:8080", "id", "")), "code");
	}

	@Test
	void 키를_넣었는데_서버_주소가_잘못되면_서버를_켜지_않는다() {
		for (String origin : new String[] {"", "http://localhost:8080/", "api.example.com"}) {
			assertThatThrownBy(() -> properties(origin, "id", "secret"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("API_ORIGIN")
				.hasMessageNotContaining("secret");
		}
		assertThatCode(() -> properties("", "", "")).doesNotThrowAnyException();
	}

	/** 1번 포트에는 서버가 없어 바로 연결이 거부된다. */
	private static SocialLoginProperties properties(String apiOrigin, String clientId, String clientSecret) {
		return new SocialLoginProperties(apiOrigin, Map.of(SocialProvider.KAKAO, new SocialLoginProperties.Provider(
			clientId, clientSecret, null, "http://localhost:1", "http://localhost:1", "http://localhost:1")));
	}

	private static void assertAuthFailed(SocialLoginClient client, String code) {
		assertThatThrownBy(() -> client.getUser(SocialProvider.KAKAO, code))
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(AuthErrorCode.SOCIAL_AUTH_FAILED);
	}
}

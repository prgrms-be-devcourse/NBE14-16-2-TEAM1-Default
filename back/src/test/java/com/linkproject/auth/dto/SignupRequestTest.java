package com.linkproject.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** 이슈 #11 완료 조건: 비밀번호 경계값(7·8·20·21자), 한글·공백 포함, 허용 특수문자 32자 각각. */
class SignupRequestTest {

	private static final String VALID_EMAIL = "user@example.com";
	private static final String VALID_PASSWORD = "Password1!";
	private static final String VALID_NICKNAME = "링크왕";
	/** 공백을 뺀 ASCII 특수문자 32자 (D-10) */
	private static final String ALLOWED_SPECIALS = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~";

	private static ValidatorFactory factory;
	private static Validator validator;

	@BeforeAll
	static void setUpValidator() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void closeValidator() {
		factory.close();
	}

	private Set<String> invalidFields(SignupRequest request) {
		return validator.validate(request).stream()
			.map(ConstraintViolation::getPropertyPath)
			.map(Object::toString)
			.collect(Collectors.toSet());
	}

	@Test
	void 규칙에_맞는_요청은_통과한다() {
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, VALID_PASSWORD, VALID_NICKNAME))).isEmpty();
	}

	@Test
	void 허용_특수문자는_32자다() {
		assertThat(ALLOWED_SPECIALS).hasSize(32);
	}

	// 비밀번호

	@ParameterizedTest
	@ValueSource(strings = {"Abcd123!", "Abcdefghijk1234567!@"})
	void 비밀번호_8자와_20자는_통과한다(String password) {
		assertThat(password.length()).isIn(8, 20);
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, password, VALID_NICKNAME))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"Abc123!", "Abcdefghijk1234567!@#"})
	void 비밀번호_7자와_21자는_거부한다(String password) {
		assertThat(password.length()).isIn(7, 21);
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, password, VALID_NICKNAME))).containsOnly("password");
	}

	static Stream<String> allowedSpecials() {
		return ALLOWED_SPECIALS.chars().mapToObj(c -> String.valueOf((char)c));
	}

	@ParameterizedTest(name = "특수문자 [{0}]")
	@MethodSource("allowedSpecials")
	void 허용_특수문자는_하나씩_모두_통과한다(String special) {
		String password = "Abcd1234" + special;

		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, password, VALID_NICKNAME))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Abcd123!가",   // 한글
		"Abcd 123!",    // 공백
		"Abcd123!★",    // ASCII가 아닌 특수문자
		"12345678!",    // 영문 없음
		"Abcdefgh!",    // 숫자 없음
		"Abcd1234",     // 특수문자 없음
		""
	})
	void 규칙에_맞지_않는_비밀번호는_거부한다(String password) {
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, password, VALID_NICKNAME))).containsOnly("password");
	}

	@ParameterizedTest
	@NullSource
	void 비밀번호가_없으면_거부한다(String password) {
		assertThat(validator.validate(new SignupRequest(VALID_EMAIL, password, VALID_NICKNAME))).hasSize(1);
	}

	// 닉네임

	@ParameterizedTest
	@ValueSource(strings = {"가나", "링크서랍왕링크서랍왕", "Link링크1"})
	void 닉네임_2자부터_10자까지_한글_영문_숫자는_통과한다(String nickname) {
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, VALID_PASSWORD, nickname))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"가", "링크서랍왕링크서랍왕1", "링크!", "링 크", "ㄱㄴㄷ", ""})
	void 규칙에_맞지_않는_닉네임은_거부한다(String nickname) {
		assertThat(invalidFields(new SignupRequest(VALID_EMAIL, VALID_PASSWORD, nickname))).containsOnly("nickname");
	}

	@ParameterizedTest
	@NullSource
	void 닉네임이_없으면_거부한다(String nickname) {
		assertThat(validator.validate(new SignupRequest(VALID_EMAIL, VALID_PASSWORD, nickname))).hasSize(1);
	}

	// 이메일

	@Test
	void 이메일은_100자까지_통과하고_101자는_거부한다() {
		String email100 = "a".repeat(64) + "@" + "b".repeat(31) + ".com";
		String email101 = "a".repeat(64) + "@" + "b".repeat(32) + ".com";

		assertThat(email100).hasSize(100);
		assertThat(invalidFields(new SignupRequest(email100, VALID_PASSWORD, VALID_NICKNAME))).isEmpty();
		assertThat(invalidFields(new SignupRequest(email101, VALID_PASSWORD, VALID_NICKNAME))).containsOnly("email");
	}

	@ParameterizedTest
	@ValueSource(strings = {"not-an-email", "user@", "@example.com", "user name@example.com", ""})
	void 이메일_형식이_아니면_거부한다(String email) {
		assertThat(invalidFields(new SignupRequest(email, VALID_PASSWORD, VALID_NICKNAME))).containsOnly("email");
	}
}

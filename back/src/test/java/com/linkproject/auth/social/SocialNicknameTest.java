package com.linkproject.auth.social;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SocialNicknameTest {

	@ParameterizedTest
	@CsvSource({"토마토, 토마토", "'우 경-빈🍅', 우경빈", "John Smith!, JohnSmith", "가나다라마바사아자차카, 가나다라마바사아자차", "ㅋㅋab, ab"})
	void 한글_영문_숫자만_10자까지_남긴다(String socialNickname, String expected) {
		assertThat(SocialNickname.from(socialNickname)).isEqualTo(expected);
	}

	@Test
	void 자음과_모음이_나뉜_한글도_그대로_쓴다() {
		assertThat(SocialNickname.from(Normalizer.normalize("토마토", Normalizer.Form.NFD))).isEqualTo("토마토");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "🍅🍅", "김", "ㅋㅋㅋ"})
	void 두_글자보다_짧으면_회원과_숫자_네_자리다(String socialNickname) {
		assertThat(SocialNickname.from(socialNickname)).matches("회원[0-9]{4}");
	}
}

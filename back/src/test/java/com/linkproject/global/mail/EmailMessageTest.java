package com.linkproject.global.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EmailMessageTest {

	@ParameterizedTest
	@CsvSource({
		"' ', 제목, 본문, 받는 주소",
		"user@example.com, , 본문, 제목",
		"user@example.com, 제목, '', 글자 본문"
	})
	void 필수_값이_비어_있으면_만들_수_없다(String to, String subject, String text, String emptyField) {
		assertThatThrownBy(() -> new EmailMessage(to, subject, text))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining(emptyField);
	}

	@Test
	void 문자열로_바꿔도_주소와_본문이_드러나지_않는다() {
		EmailMessage message = new EmailMessage("user@example.com", "제목", "K7M2QX", "<p>K7M2QX</p>");

		assertThat(message.toString()).doesNotContain("user@example.com", "K7M2QX");
	}
}

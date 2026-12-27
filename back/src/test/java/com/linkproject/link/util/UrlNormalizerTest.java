package com.linkproject.link.util;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UrlNormalizerTest {

	@ParameterizedTest
	@ValueSource(strings = {
		"https://spring.io/blog",
		"HTTP://Spring.io",
		"  https://spring.io/blog  ",
		"https://spring.io:8443/blog?page=1#top",
		"https://한글.kr/글",
		"http://[::1]:8080/a"
	})
	void 올바른_URL은_통과한다(String url) {
		assertThatCode(() -> UrlNormalizer.validate(url)).doesNotThrowAnyException();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {
		"   ",
		"spring.io/blog",
		"ftp://spring.io/file",
		"https://",
		"https:///a",
		"https://a..b.com/x"
	})
	void 잘못된_URL은_예외를_던진다(String url) {
		assertThatThrownBy(() -> UrlNormalizer.validate(url)).isInstanceOf(IllegalArgumentException.class);
	}
}

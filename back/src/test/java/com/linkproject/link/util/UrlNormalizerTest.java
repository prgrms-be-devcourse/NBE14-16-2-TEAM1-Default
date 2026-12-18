package com.linkproject.link.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlNormalizerTest {

	private static final String BASE = "https://spring.io/blog";

	@ParameterizedTest
	@ValueSource(strings = {
		"https://spring.io/blog",
		"  https://spring.io/blog  ",
		"HTTPS://spring.io/blog",
		"https://Spring.IO/blog",
		"https://spring.io/blog/",
		"https://spring.io/blog///"
	})
	void 표기만_다른_같은_URL은_해시가_같다(String url) {
		assertThat(UrlNormalizer.hash(url)).isEqualTo(UrlNormalizer.hash(BASE));
	}

	@Test
	void 스킴과_호스트는_소문자로_경로_끝_슬래시는_제거한다() {
		assertThat(UrlNormalizer.normalize(" HTTPS://Spring.IO/blog/ ")).isEqualTo("https://spring.io/blog");
	}

	@Test
	void 경로와_쿼리의_대소문자는_구분한다() {
		assertThat(UrlNormalizer.hash("https://spring.io/Blog")).isNotEqualTo(UrlNormalizer.hash(BASE));
		assertThat(UrlNormalizer.normalize("https://Example.com/a?Q=Value")).isEqualTo("https://example.com/a?Q=Value");
	}

	@Test
	void 경로가_다르면_해시가_다르다() {
		assertThat(UrlNormalizer.hash("https://spring.io/guides")).isNotEqualTo(UrlNormalizer.hash(BASE));
	}

	@Test
	void 쿼리와_프래그먼트는_유지하고_그_앞의_경로_끝_슬래시만_제거한다() {
		assertThat(UrlNormalizer.normalize("https://spring.io/blog/?page=2#top"))
			.isEqualTo("https://spring.io/blog?page=2#top");
	}

	@Test
	void 루트_경로의_슬래시도_제거한다() {
		assertThat(UrlNormalizer.normalize("https://spring.io/")).isEqualTo("https://spring.io");
	}

	@Test
	void 포트는_유지하고_userinfo의_대소문자는_구분한다() {
		assertThat(UrlNormalizer.normalize("http://User:Pw@Example.COM:8080/a"))
			.isEqualTo("http://User:Pw@example.com:8080/a");
	}

	@Test
	void 해시는_16진수_64자다() {
		assertThat(UrlNormalizer.hash(BASE)).hasSize(64).matches("[0-9a-f]{64}");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   ", "spring.io/blog", "ftp://spring.io/blog", "javascript://alert(1)"})
	void http_https가_아니면_예외(String url) {
		assertThatThrownBy(() -> UrlNormalizer.normalize(url)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void null이면_예외() {
		assertThatThrownBy(() -> UrlNormalizer.normalize(null)).isInstanceOf(IllegalArgumentException.class);
	}
}

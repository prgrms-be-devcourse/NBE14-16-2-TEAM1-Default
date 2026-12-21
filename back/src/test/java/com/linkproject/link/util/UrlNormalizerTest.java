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

	@ParameterizedTest
	@ValueSource(strings = {
		"https://example.com/공지",
		"https://example.com/%ea%b3%b5%ec%a7%80",
		"https://example.com/%EA%B3%B5%EC%A7%80/"
	})
	void 한글_경로와_퍼센트_인코딩_표기가_달라도_해시가_같다(String url) {
		assertThat(UrlNormalizer.normalize(url)).isEqualTo("https://example.com/%EA%B3%B5%EC%A7%80");
	}

	@Test
	void 한글_도메인은_퓨니코드로_바꾼다() {
		assertThat(UrlNormalizer.normalize("https://예시.kr/")).isEqualTo("https://xn--vv4b11d.kr");
		assertThat(UrlNormalizer.hash("https://예시.kr/")).isEqualTo(UrlNormalizer.hash("https://XN--VV4B11D.kr"));
	}

	@Test
	void 쿼리와_프래그먼트의_한글_공백도_인코딩하고_구분_문자는_그대로_둔다() {
		assertThat(UrlNormalizer.normalize("https://example.com/search?q=스프링 부트&page=1#목차"))
			.isEqualTo("https://example.com/search?q=%EC%8A%A4%ED%94%84%EB%A7%81%20%EB%B6%80%ED%8A%B8&page=1"
				+ "#%EB%AA%A9%EC%B0%A8");
	}

	@Test
	void 인코딩할_필요가_없는_문자는_디코딩하고_구분_문자의_인코딩은_유지한다() {
		assertThat(UrlNormalizer.normalize("https://example.com/%7Euser/a%2Fb?x=%41%26"))
			.isEqualTo("https://example.com/~user/a%2Fb?x=A%26");
	}

	@Test
	void 잘못_쓴_퍼센트는_인코딩한다() {
		assertThat(UrlNormalizer.normalize("https://example.com/100%")).isEqualTo("https://example.com/100%25");
	}

	@Test
	void IPv6_호스트와_포트는_유지한다() {
		assertThat(UrlNormalizer.normalize("http://[::1]:8080/a/")).isEqualTo("http://[::1]:8080/a");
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

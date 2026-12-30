package com.linkproject.link.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 링크 저장(UrlNormalizer, #9)이 받는 URL을 가져오기에서도 받을 수 있는지 확인한다.
 */
class RequestUriTest {

	@Test
	void 한글_도메인은_퓨니코드로_바꾼다() throws URISyntaxException {
		URI uri = RequestUri.parse("http://한글도메인.kr/");

		assertThat(uri.getHost()).isEqualTo(IDN.toASCII("한글도메인.kr")).startsWith("xn--");
		assertThat(uri.toASCIIString()).isEqualTo("http://" + IDN.toASCII("한글도메인.kr") + "/");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '>', value = {
		"https://example.com/?q=a b          > https://example.com/?q=a%20b",
		"https://example.com/?q=a|b          > https://example.com/?q=a%7Cb",
		"https://example.com/위키/문서         > https://example.com/%EC%9C%84%ED%82%A4/%EB%AC%B8%EC%84%9C",
		"https://example.com/?a[]=1&b=\"x\"  > https://example.com/?a%5B%5D=1&b=%22x%22",
		"https://example.com/?emoji=😀       > https://example.com/?emoji=%F0%9F%98%80",
		"https://example.com/path#섹션        > https://example.com/path#%EC%84%B9%EC%85%98"
	})
	void URI에_쓸_수_없는_문자만_인코딩한다(String input, String expected) throws URISyntaxException {
		assertThat(RequestUri.parse(input.strip()).toASCIIString()).isEqualTo(expected.strip());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '>', value = {
		"https://example.com/a%20b?q=%EA%B0%80   > https://example.com/a%20b?q=%EA%B0%80",
		"https://example.com/100%                > https://example.com/100%25",
		"https://example.com/?q=%zz              > https://example.com/?q=%25zz",
		"https://example.com/a?x=1&y=2;z=(3)     > https://example.com/a?x=1&y=2;z=(3)"
	})
	void 이미_인코딩된_부분은_두_번_인코딩하지_않는다(String input, String expected) throws URISyntaxException {
		assertThat(RequestUri.parse(input.strip()).toASCIIString()).isEqualTo(expected.strip());
	}

	@Test
	void 포트_아이디_IPv6_리터럴은_유지한다() throws URISyntaxException {
		URI withPort = RequestUri.parse("http://user:pw@한글.kr:8080/p");
		URI ipv6 = RequestUri.parse("http://[::1]:8080/p");

		assertThat(withPort.getUserInfo()).isEqualTo("user:pw");
		assertThat(withPort.getHost()).isEqualTo(IDN.toASCII("한글.kr"));
		assertThat(withPort.getPort()).isEqualTo(8080);
		assertThat(ipv6.getHost()).isEqualTo("[::1]");
		assertThat(ipv6.getPort()).isEqualTo(8080);
	}

	@Test
	void 상대_경로_리다이렉트도_인코딩한다() throws URISyntaxException {
		URI base = URI.create("https://example.com/a/b");

		assertThat(base.resolve(RequestUri.parse("/검색?q=a b")).toASCIIString())
				.isEqualTo("https://example.com/%EA%B2%80%EC%83%89?q=a%20b");
		assertThat(base.resolve(RequestUri.parse("c d")).toASCIIString())
				.isEqualTo("https://example.com/a/c%20d");
	}

	@Test
	void 호스트에_공백이_있으면_잘못된_주소다() {
		assertThatThrownBy(() -> RequestUri.parse("http://exa mple.com/"))
				.isInstanceOfAny(URISyntaxException.class, IllegalArgumentException.class);
	}
}

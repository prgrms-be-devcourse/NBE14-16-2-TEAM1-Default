package com.linkproject.ai.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/**
 * 이슈 #37 완료 조건: 차단 대상 주소 테스트. IP를 직접 적은 주소는 DNS 조회 없이 판정되므로 네트워크가 필요 없다.
 */
class UrlSafetyCheckerTest {

	private final UrlSafetyChecker checker = new UrlSafetyChecker();

	@ParameterizedTest
	@ValueSource(strings = {
		"http://127.0.0.1/",
		"http://127.1.2.3:8080/h2-console",
		"http://[::1]/",
		"http://0.0.0.0/",
		"http://10.0.0.1/",
		"http://172.16.0.1/",
		"http://172.31.255.255/",
		"http://192.168.0.1/",
		"http://169.254.169.254/latest/meta-data/",
		"http://100.64.0.1/",
		"http://[fe80::1]/",
		"http://[fc00::1]/",
		"http://[fd12:3456::1]/",
		"http://[::ffff:127.0.0.1]/",
		"http://224.0.0.1/",
		"http://255.255.255.255/"
	})
	void 내부망_주소는_차단한다(String url) {
		assertThat(checker.check(URI.create(url))).contains(PageFetchFailure.BLOCKED_ADDRESS);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"http://8.8.8.8/",
		"https://93.184.215.14/path?q=1",
		"http://172.15.255.255/",
		"http://172.32.0.1/",
		"http://100.63.255.255/",
		"http://100.128.0.1/",
		"http://[2001:4860:4860::8888]/"
	})
	void 공개_주소는_허용한다(String url) {
		assertThat(checker.check(URI.create(url))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"ftp://8.8.8.8/file",
		"file:///etc/passwd",
		"javascript:alert(1)",
		"mailto:me@test.com",
		"/relative/path",
		"http:///no-host"
	})
	void http_https가_아니거나_호스트가_없으면_잘못된_주소다(String url) {
		assertThat(checker.check(URI.create(url))).contains(PageFetchFailure.INVALID_URL);
	}

	@Test
	void 스킴은_대소문자를_가리지_않는다() {
		assertThat(checker.check(URI.create("HTTPS://8.8.8.8/"))).isEmpty();
	}

	@Test
	void localhost_이름도_IP로_바꿔서_차단한다() {
		UrlSafetyChecker stub = new UrlSafetyChecker(
				host -> new InetAddress[] {InetAddress.getByAddress(host, new byte[] {127, 0, 0, 1})},
				UrlSafetyChecker::isInternalAddress);

		assertThat(stub.check(URI.create("http://localhost:8080/"))).contains(PageFetchFailure.BLOCKED_ADDRESS);
	}

	@Test
	void 공개_도메인이라도_IP_중_하나가_내부_주소면_차단한다() {
		UrlSafetyChecker stub = new UrlSafetyChecker(
				host -> new InetAddress[] {
					InetAddress.getByAddress(host, new byte[] {8, 8, 8, 8}),
					InetAddress.getByAddress(host, new byte[] {10, 0, 0, 5})
				},
				UrlSafetyChecker::isInternalAddress);

		assertThat(stub.check(URI.create("https://evil.example/"))).contains(PageFetchFailure.BLOCKED_ADDRESS);
	}

	@Test
	void 없는_도메인은_주소를_찾을_수_없음이다() {
		UrlSafetyChecker stub = new UrlSafetyChecker(
				host -> {
					throw new UnknownHostException(host);
				},
				UrlSafetyChecker::isInternalAddress);

		assertThat(stub.check(URI.create("https://no-such-host.example/"))).contains(PageFetchFailure.UNKNOWN_HOST);
	}
}

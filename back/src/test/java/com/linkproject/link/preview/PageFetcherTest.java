package com.linkproject.link.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 테스트 안에서 띄운 로컬 HTTP 서버로 확인한다 (외부 인터넷에 의존하지 않음).
 * 로컬 서버는 127.0.0.1이라 원래 차단 대상이므로, 대부분의 테스트는 루프백만 허용한 검사기를 쓴다.
 * "internal.test"는 10.0.0.1로 풀리는 가짜 내부 도메인이다.
 */
class PageFetcherTest {

	/**
	 * 대부분의 테스트에 쓰는 넉넉한 제한. 클래스에서 처음 실행되는 테스트는 HttpClient·Jsoup 준비 시간까지 포함되므로,
	 * 느린 CI에서도 시간 초과로 결과가 바뀌지 않게 한다.
	 */
	private static final Duration TIMEOUT = Duration.ofSeconds(3);
	/** 시간 초과를 확인하는 테스트 전용. /slow는 2초 뒤에 답하므로 반드시 넘는다. */
	private static final Duration SHORT_TIMEOUT = Duration.ofMillis(500);
	private static final int MAX_BODY_BYTES = 1024;
	private static final int MAX_REDIRECTS = 3;

	private HttpServer server;
	private String baseUrl;
	private final AtomicInteger requestCount = new AtomicInteger();

	private final UrlSafetyChecker loopbackAllowedChecker = new UrlSafetyChecker(
			host -> "internal.test".equals(host)
					? new InetAddress[] {InetAddress.getByAddress(host, new byte[] {10, 0, 0, 1})}
					: InetAddress.getAllByName(host),
			address -> !address.isLoopbackAddress() && UrlSafetyChecker.isInternalAddress(address));

	private final PageFetcher fetcher = new PageFetcher(
			loopbackAllowedChecker, TIMEOUT, MAX_BODY_BYTES, MAX_REDIRECTS);

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.setExecutor(Executors.newCachedThreadPool());
		server.createContext("/page", exchange -> html(exchange, 200,
				"<html><head><title>  스프링 가이드 </title><script>var secret = 1;</script></head>"
						+ "<body><h1>Spring</h1></body></html>"));
		server.createContext("/og", exchange -> html(exchange, 200, """
				<html><head><title>탭 제목</title><meta name="description" content="검색용 설명">
				<meta property="og:title" content="  공유용
				제목 "><meta property="og:description" content="공유용 설명">
				<meta property="og:image" content="/images/og.png"></head></html>"""));
		server.createContext("/empty-og", exchange -> html(exchange, 200, """
				<html><head><title>탭 제목</title><meta property="og:title" content=" ">
				<meta property="og:description" content=""><meta name="Description" content="검색용 설명">
				<meta name="og:image" content="https://cdn.example.com/a.png"></head></html>"""));
		server.createContext("/bad-image", exchange -> html(exchange, 200, """
				<html><head><meta property="og:image" content="javascript:alert(1)"></head></html>"""));
		server.createContext("/no-title", exchange -> html(exchange, 200, "<html><body>제목 없음</body></html>"));
		server.createContext("/empty-image", exchange -> html(exchange, 200, """
				<html><head><meta property="og:image" content=" "></head></html>"""));
		server.createContext("/second-image", exchange -> html(exchange, 200, """
				<html><head><meta property="og:image" content=""><meta property="og:image" content="data:image/png,a">
				<meta property="og:image" content="/images/og.png"></head></html>"""));
		server.createContext("/redirect", exchange -> redirect(exchange, "/page"));
		server.createContext("/to-raw", exchange -> redirect(exchange, "/page?q=a b|c"));
		server.createContext("/to-ipv6-loopback", exchange -> redirect(exchange, "http://[::127.0.0.1]/admin"));
		server.createContext("/to-internal", exchange -> redirect(exchange, "http://internal.test/admin"));
		server.createContext("/to-ftp", exchange -> redirect(exchange, "ftp://8.8.8.8/file"));
		server.createContext("/loop", exchange -> redirect(exchange, "/loop"));
		server.createContext("/missing", exchange -> html(exchange, 404, "<html><title>Not Found</title></html>"));
		server.createContext("/server-error", exchange -> html(exchange, 500, "<html></html>"));
		server.createContext("/no-location", exchange -> {
			requestCount.incrementAndGet();
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		server.createContext("/slow", exchange -> {
			try {
				Thread.sleep(2_000);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			html(exchange, 200, "<html><title>늦음</title></html>");
		});
		server.createContext("/pdf", exchange -> respond(exchange, 200, "application/pdf", "%PDF-1.4"));
		server.createContext("/large", exchange -> html(exchange, 200,
				"<html><title>큰 페이지</title><body>" + "가".repeat(10_000) + "<meta name='description' content='뒤쪽 설명'></body></html>"));
		server.start();
		baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	@Test
	void og_값이_없으면_title을_제목으로_쓴다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/page");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.title()).isEqualTo("스프링 가이드");
		assertThat(result.description()).isNull();
		assertThat(result.thumbnailUrl()).isNull();
		assertThat(result.failure()).isNull();
	}

	@Test
	void og_값을_먼저_쓰고_공백을_정리하며_썸네일은_절대_주소로_바꾼다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/og");

		assertThat(result.title()).isEqualTo("공유용 제목");
		assertThat(result.description()).isEqualTo("공유용 설명");
		assertThat(result.thumbnailUrl()).isEqualTo(baseUrl + "/images/og.png");
	}

	@Test
	void og_값이_비어_있으면_title과_meta_description을_쓰고_name에_넣은_og도_읽는다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/empty-og");

		assertThat(result.title()).isEqualTo("탭 제목");
		assertThat(result.description()).isEqualTo("검색용 설명");
		assertThat(result.thumbnailUrl()).isEqualTo("https://cdn.example.com/a.png");
	}

	@Test
	void 썸네일_주소가_비어_있으면_페이지_주소를_쓰지_않는다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/empty-image");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.thumbnailUrl()).isNull();
	}

	@Test
	void 비었거나_http가_아닌_썸네일은_건너뛰고_다음_것을_쓴다() {
		assertThat(fetcher.fetch(baseUrl + "/second-image").thumbnailUrl()).isEqualTo(baseUrl + "/images/og.png");
	}

	@Test
	void http가_아닌_썸네일_주소는_버린다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/bad-image");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.thumbnailUrl()).isNull();
	}

	@Test
	void 제목이_없으면_null이다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/no-title");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.title()).isNull();
	}

	@Test
	void 상대_경로_리다이렉트를_따라간다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/redirect");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.title()).isEqualTo("스프링 가이드");
	}

	@Test
	void 인코딩_안_된_공백_파이프_한글이_있어도_가져온다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/page?q=검색 a|b");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.title()).isEqualTo("스프링 가이드");
	}

	@Test
	void 리다이렉트_주소에_인코딩_안_된_문자가_있어도_따라간다() {
		assertThat(fetcher.fetch(baseUrl + "/to-raw").failure()).isNull();
	}

	@Test
	void 리다이렉트로_IPv6에_담긴_내부_주소에_가면_차단한다() {
		assertThat(fetcher.fetch(baseUrl + "/to-ipv6-loopback").failure())
				.isEqualTo(PageFetchFailure.BLOCKED_ADDRESS);
	}

	@Test
	void 리다이렉트로_내부_주소에_가면_차단한다() {
		assertThat(fetcher.fetch(baseUrl + "/to-internal").failure()).isEqualTo(PageFetchFailure.BLOCKED_ADDRESS);
	}

	@Test
	void 리다이렉트로_http가_아닌_주소에_가면_잘못된_주소다() {
		assertThat(fetcher.fetch(baseUrl + "/to-ftp").failure()).isEqualTo(PageFetchFailure.INVALID_URL);
	}

	@Test
	void 리다이렉트가_최대_횟수를_넘으면_멈춘다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/loop");

		assertThat(result.failure()).isEqualTo(PageFetchFailure.TOO_MANY_REDIRECTS);
	}

	@Test
	void 리다이렉트_주소가_없으면_오류_응답이다() {
		assertThat(fetcher.fetch(baseUrl + "/no-location").failure()).isEqualTo(PageFetchFailure.HTTP_ERROR);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/missing", "/server-error"})
	void 오류_상태_코드는_실패다(String path) {
		assertThat(fetcher.fetch(baseUrl + path).failure()).isEqualTo(PageFetchFailure.HTTP_ERROR);
	}

	@Test
	void 응답이_늦으면_시간_초과다() {
		PageFetcher shortTimeoutFetcher = new PageFetcher(
				loopbackAllowedChecker, SHORT_TIMEOUT, MAX_BODY_BYTES, MAX_REDIRECTS);

		assertThat(shortTimeoutFetcher.fetch(baseUrl + "/slow").failure()).isEqualTo(PageFetchFailure.TIMEOUT);
	}

	@Test
	void HTML이_아니면_지원하지_않는_내용이다() {
		assertThat(fetcher.fetch(baseUrl + "/pdf").failure()).isEqualTo(PageFetchFailure.UNSUPPORTED_CONTENT);
	}

	@Test
	void 최대_크기를_넘는_응답은_앞부분만_읽는다() {
		PageFetchResult result = fetcher.fetch(baseUrl + "/large");

		assertThat(result.isSuccess()).isTrue();
		assertThat(result.title()).isEqualTo("큰 페이지");
		assertThat(result.description()).as("최대 크기 뒤에 있는 값은 읽지 않는다").isNull();
	}

	@Test
	void 기본_설정은_localhost를_요청_전에_차단한다() {
		PageFetcher defaultFetcher = new PageFetcher(new UrlSafetyChecker());

		PageFetchResult result = defaultFetcher.fetch(baseUrl + "/no-location");

		assertThat(result.failure()).isEqualTo(PageFetchFailure.BLOCKED_ADDRESS);
		assertThat(requestCount).hasValue(0);
	}

	@Test
	void 기본_설정은_D25_상한을_쓴다() {
		assertThat(PageFetcher.TIMEOUT).isEqualTo(Duration.ofSeconds(5));
		assertThat(PageFetcher.MAX_BODY_BYTES).isEqualTo(1024 * 1024);
		assertThat(PageFetcher.MAX_REDIRECTS).isEqualTo(3);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "not a url", "http://exa mple.com/", "ftp://8.8.8.8/", "://missing-scheme"})
	void 잘못된_주소도_예외_없이_실패_결과를_돌려준다(String url) {
		assertThatCode(() -> fetcher.fetch(url)).doesNotThrowAnyException();
		assertThat(fetcher.fetch(url).failure()).isEqualTo(PageFetchFailure.INVALID_URL);
	}

	@Test
	void 연결할_수_없는_주소도_예외_없이_실패_결과를_돌려준다() throws IOException {
		int closedPort;
		try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			closedPort = socket.getLocalPort();
		}

		PageFetchResult result = fetcher.fetch("http://127.0.0.1:" + closedPort + "/page");

		assertThat(result.isSuccess()).isFalse();
		assertThat(result.failure()).isEqualTo(PageFetchFailure.NETWORK_ERROR);
	}

	@Test
	void null_주소도_예외_없이_실패_결과를_돌려준다() {
		assertThatCode(() -> fetcher.fetch(null)).doesNotThrowAnyException();
		assertThat(fetcher.fetch(null).failure()).isEqualTo(PageFetchFailure.INVALID_URL);
	}

	private void html(HttpExchange exchange, int status, String body) throws IOException {
		respond(exchange, status, "text/html; charset=UTF-8", body);
	}

	private void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
		requestCount.incrementAndGet();
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", contentType);
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream output = exchange.getResponseBody()) {
			output.write(bytes);
		}
	}

	private void redirect(HttpExchange exchange, String location) throws IOException {
		requestCount.incrementAndGet();
		exchange.getResponseHeaders().set("Location", location);
		exchange.sendResponseHeaders(302, -1);
		exchange.close();
	}
}

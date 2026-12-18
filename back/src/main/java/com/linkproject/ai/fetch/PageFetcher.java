package com.linkproject.ai.fetch;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.UnsupportedMimeTypeException;
import org.jsoup.nodes.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 링크 페이지의 제목과 본문 앞부분을 가져온다. 링크 자동 보강(#38)·정보 새로고침(#40)이 쓴다.
 *
 * <p>안전장치 (기능 명세 D-25): 전체 5초, 응답 최대 1MB(넘는 부분은 읽지 않음), 리다이렉트 최대 3회.
 * 리다이렉트는 Jsoup에 맡기지 않고 직접 따라가며, 이동할 주소마다 {@link UrlSafetyChecker}로 다시 검사한다.
 *
 * <p>어떤 경우에도 예외를 던지지 않고 실패 사유를 담은 결과를 돌려준다. LLM·외부 페이지 장애가 링크 저장을 막지 않게 하기 위해서다.
 */
@Slf4j
@Component
public class PageFetcher {

	public static final Duration TIMEOUT = Duration.ofSeconds(5);
	public static final int MAX_BODY_BYTES = 1024 * 1024;
	public static final int MAX_REDIRECTS = 3;
	/** LLM에 넘길 본문 길이. 3줄 요약·서랍 추천에 충분하고 토큰 비용이 적은 정도. */
	public static final int MAX_TEXT_LENGTH = 3000;

	private static final String USER_AGENT = "Mozilla/5.0 (compatible; LinkDrawerBot/1.0)";

	private final UrlSafetyChecker urlSafetyChecker;
	private final Duration timeout;
	private final int maxBodyBytes;
	private final int maxRedirects;
	private final int maxTextLength;

	@Autowired
	public PageFetcher(UrlSafetyChecker urlSafetyChecker) {
		this(urlSafetyChecker, TIMEOUT, MAX_BODY_BYTES, MAX_REDIRECTS, MAX_TEXT_LENGTH);
	}

	/** 테스트에서 시간·크기 제한을 줄여 쓰려고 둔 생성자. */
	PageFetcher(UrlSafetyChecker urlSafetyChecker, Duration timeout, int maxBodyBytes, int maxRedirects,
			int maxTextLength) {
		this.urlSafetyChecker = urlSafetyChecker;
		this.timeout = timeout;
		this.maxBodyBytes = maxBodyBytes;
		this.maxRedirects = maxRedirects;
		this.maxTextLength = maxTextLength;
	}

	public PageFetchResult fetch(String url) {
		if (url == null || url.isBlank()) {
			return failure(url, PageFetchFailure.INVALID_URL, null);
		}
		try {
			return fetchFollowingRedirects(new URI(url.strip()));
		} catch (URISyntaxException | IllegalArgumentException exception) {
			return failure(url, PageFetchFailure.INVALID_URL, exception);
		} catch (SocketTimeoutException | HttpTimeoutException exception) {
			// Jsoup 1.24는 Java HttpClient를 써서 HttpTimeoutException, 예전 방식은 SocketTimeoutException
			return failure(url, PageFetchFailure.TIMEOUT, exception);
		} catch (UnknownHostException exception) {
			return failure(url, PageFetchFailure.UNKNOWN_HOST, exception);
		} catch (UnsupportedMimeTypeException exception) {
			return failure(url, PageFetchFailure.UNSUPPORTED_CONTENT, exception);
		} catch (IOException | RuntimeException exception) {
			return failure(url, PageFetchFailure.NETWORK_ERROR, exception);
		}
	}

	private PageFetchResult fetchFollowingRedirects(URI uri) throws IOException, URISyntaxException {
		long deadline = System.nanoTime() + timeout.toNanos();
		URI current = uri;
		for (int redirects = 0; ; redirects++) {
			Optional<PageFetchFailure> unsafe = urlSafetyChecker.check(current);
			if (unsafe.isPresent()) {
				return failure(uri.toString(), unsafe.get(), null);
			}
			long remainingMillis = Duration.ofNanos(deadline - System.nanoTime()).toMillis();
			if (remainingMillis <= 0) {
				return failure(uri.toString(), PageFetchFailure.TIMEOUT, null);
			}

			Connection.Response response = Jsoup.connect(current.toString())
					.userAgent(USER_AGENT)
					.timeout((int)remainingMillis)
					.maxBodySize(maxBodyBytes)
					.followRedirects(false)
					.ignoreHttpErrors(true)
					.execute();

			int status = response.statusCode();
			if (isRedirect(status)) {
				String location = response.header("Location");
				if (location == null || location.isBlank()) {
					return failure(uri.toString(), PageFetchFailure.HTTP_ERROR, null);
				}
				if (redirects >= maxRedirects) {
					return failure(uri.toString(), PageFetchFailure.TOO_MANY_REDIRECTS, null);
				}
				current = current.resolve(new URI(location.strip()));
				continue;
			}
			if (status < 200 || status >= 300) {
				return failure(uri.toString(), PageFetchFailure.HTTP_ERROR, null);
			}
			return toResult(response.parse());
		}
	}

	private PageFetchResult toResult(Document document) {
		String text = document.body() == null ? "" : document.body().text();
		if (text.length() > maxTextLength) {
			text = text.substring(0, maxTextLength);
		}
		return PageFetchResult.success(document.title().strip(), text);
	}

	private static boolean isRedirect(int status) {
		return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
	}

	private static PageFetchResult failure(String url, PageFetchFailure failure, Exception cause) {
		log.debug("페이지 가져오기 실패: url={}, reason={}, cause={}", url, failure,
				cause == null ? null : cause.toString());
		return PageFetchResult.failure(failure);
	}
}

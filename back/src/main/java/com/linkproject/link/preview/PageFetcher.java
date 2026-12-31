package com.linkproject.link.preview;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;
import java.util.stream.Stream;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.UnsupportedMimeTypeException;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 링크 페이지의 제목·설명·썸네일 주소를 가져온다. 썸네일은 주소만 읽고 그림은 요청하지 않는다.
 *
 * <p>안전장치 (기능 명세 D-25): 전체 5초, 응답 최대 1MB(넘는 부분은 읽지 않음), 리다이렉트 최대 3회.
 * 리다이렉트는 Jsoup에 맡기지 않고 직접 따라가며, 이동할 주소마다 {@link UrlSafetyChecker}로 다시 검사한다.
 *
 * <p>어떤 경우에도 예외를 던지지 않고 실패 사유를 담은 결과를 돌려준다. 외부 페이지 장애가 링크 저장을 막지 않게 하기 위해서다.
 */
@Slf4j
@Component
public class PageFetcher {

	public static final Duration TIMEOUT = Duration.ofSeconds(5);
	public static final int MAX_BODY_BYTES = 1024 * 1024;
	public static final int MAX_REDIRECTS = 3;

	private static final String USER_AGENT = "Mozilla/5.0 (compatible; LinkDrawerBot/1.0)";

	private final UrlSafetyChecker urlSafetyChecker;
	private final Duration timeout;
	private final int maxBodyBytes;
	private final int maxRedirects;

	@Autowired
	public PageFetcher(UrlSafetyChecker urlSafetyChecker) {
		this(urlSafetyChecker, TIMEOUT, MAX_BODY_BYTES, MAX_REDIRECTS);
	}

	/** 테스트에서 시간·크기 제한을 줄여 쓰려고 둔 생성자. */
	PageFetcher(UrlSafetyChecker urlSafetyChecker, Duration timeout, int maxBodyBytes, int maxRedirects) {
		this.urlSafetyChecker = urlSafetyChecker;
		this.timeout = timeout;
		this.maxBodyBytes = maxBodyBytes;
		this.maxRedirects = maxRedirects;
	}

	public PageFetchResult fetch(String url) {
		if (url == null || url.isBlank()) {
			return failure(url, PageFetchFailure.INVALID_URL, null);
		}
		URI uri;
		try {
			uri = RequestUri.parse(url);
		} catch (URISyntaxException | IllegalArgumentException exception) {
			return failure(url, PageFetchFailure.INVALID_URL, exception);
		}
		try {
			return fetchFollowingRedirects(uri);
		} catch (RuntimeException exception) {
			// 예상하지 못한 오류도 링크 저장으로 번지지 않게 결과로 바꾼다
			return failure(url, PageFetchFailure.NETWORK_ERROR, exception);
		}
	}

	/** 실패 로그에는 처음 주소가 아니라 실제로 막히거나 실패한 주소(current)를 남긴다. */
	private PageFetchResult fetchFollowingRedirects(URI uri) {
		long deadline = System.nanoTime() + timeout.toNanos();
		URI current = uri;
		for (int redirects = 0; ; redirects++) {
			Optional<PageFetchFailure> unsafe = urlSafetyChecker.check(current, remaining(deadline));
			if (unsafe.isPresent()) {
				return failure(current, unsafe.get(), null);
			}
			Duration remaining = remaining(deadline);
			if (remaining.isZero()) {
				return failure(current, PageFetchFailure.TIMEOUT, null);
			}

			Connection.Response response;
			try {
				response = Jsoup.connect(current.toASCIIString())
						.userAgent(USER_AGENT)
						.timeout((int)remaining.toMillis())
						.maxBodySize(maxBodyBytes)
						.followRedirects(false)
						.ignoreHttpErrors(true)
						.execute();
			} catch (IOException exception) {
				return failure(current, toFailure(exception), exception);
			}

			int status = response.statusCode();
			if (isRedirect(status)) {
				String location = response.header("Location");
				if (location == null || location.isBlank()) {
					return failure(current, PageFetchFailure.HTTP_ERROR, null);
				}
				if (redirects >= maxRedirects) {
					return failure(current, PageFetchFailure.TOO_MANY_REDIRECTS, null);
				}
				try {
					current = current.resolve(RequestUri.parse(location));
				} catch (URISyntaxException | IllegalArgumentException exception) {
					return failure(location, PageFetchFailure.INVALID_URL, exception);
				}
				continue;
			}
			if (status < 200 || status >= 300) {
				return failure(current, PageFetchFailure.HTTP_ERROR, null);
			}
			try {
				return toResult(response.parse());
			} catch (IOException exception) {
				return failure(current, toFailure(exception), exception);
			}
		}
	}

	/** 남은 시간. 다 쓰면 0. DNS 조회와 요청이 같은 마감 시각을 나눠 쓴다. */
	private static Duration remaining(long deadline) {
		long nanos = deadline - System.nanoTime();
		return nanos <= 0 ? Duration.ZERO : Duration.ofMillis(Math.max(Duration.ofNanos(nanos).toMillis(), 1));
	}

	private static PageFetchFailure toFailure(IOException exception) {
		// Jsoup 1.24는 Java HttpClient를 써서 HttpTimeoutException, 예전 방식은 SocketTimeoutException
		if (exception instanceof SocketTimeoutException || exception instanceof HttpTimeoutException) {
			return PageFetchFailure.TIMEOUT;
		}
		if (exception instanceof UnknownHostException) {
			return PageFetchFailure.UNKNOWN_HOST;
		}
		if (exception instanceof UnsupportedMimeTypeException) {
			return PageFetchFailure.UNSUPPORTED_CONTENT;
		}
		return PageFetchFailure.NETWORK_ERROR;
	}

	private static PageFetchResult toResult(Document document) {
		String title = metaContent(document, "og:title")
				.orElseGet(() -> document.title().isBlank() ? null : document.title().strip());
		String description = metaContent(document, "og:description")
				.or(() -> metaContent(document, "description"))
				.orElse(null);
		// 상대 주소는 페이지 주소 기준의 절대 주소로 바꾼다
		String thumbnailUrl = metas(document, "og:image")
				.map(meta -> meta.absUrl("content"))
				.filter(PageFetcher::isHttpUrl)
				.findFirst()
				.orElse(null);
		return PageFetchResult.success(title, description, thumbnailUrl);
	}

	private static Optional<String> metaContent(Document document, String name) {
		return metas(document, name)
				.map(meta -> meta.attr("content").replaceAll("\\s+", " ").strip())
				.findFirst();
	}

	/** 값이 비어 있지 않은 meta 태그. og 값은 property에 넣는 것이 표준이지만 name에 넣는 사이트도 있어 둘 다 본다. */
	private static Stream<Element> metas(Document document, String name) {
		return document.select("meta[property=%1$s], meta[name=%1$s]".formatted(name)).stream()
				.filter(meta -> !meta.attr("content").isBlank());
	}

	/** javascript:, data: 같은 주소가 응답에 담기지 않게 한다. */
	private static boolean isHttpUrl(String url) {
		return url.regionMatches(true, 0, "http://", 0, 7) || url.regionMatches(true, 0, "https://", 0, 8);
	}

	private static boolean isRedirect(int status) {
		return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
	}

	private static PageFetchResult failure(URI url, PageFetchFailure failure, Exception cause) {
		return failure(url.toString(), failure, cause);
	}

	private static PageFetchResult failure(String url, PageFetchFailure failure, Exception cause) {
		log.debug("페이지 가져오기 실패: url={}, reason={}, cause={}", url, failure,
				cause == null ? null : cause.toString());
		return PageFetchResult.failure(failure);
	}
}

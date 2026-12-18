package com.linkproject.link.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 링크 중복 판단을 위한 URL 정규화와 해시 (팀 API 명세 2-1).
 *
 * <ol>
 *   <li>앞뒤 공백 제거</li>
 *   <li>스킴·호스트를 소문자로 (경로·쿼리는 대소문자를 구분하므로 그대로 둔다)</li>
 *   <li>경로 끝의 / 제거</li>
 *   <li>결과를 SHA-256으로 해시해 16진수 64자로 만든다</li>
 * </ol>
 *
 * <p>예: {@code " HTTPS://Spring.IO/blog/ "}와 {@code "https://spring.io/blog"}는 같은 해시가 된다.
 * http·https 형식 검증(INVALID_URL)은 호출하는 쪽에서 먼저 한다.
 */
public final class UrlNormalizer {

	private static final String SCHEME_SEPARATOR = "://";

	private UrlNormalizer() {
	}

	/** 정규화한 URL의 SHA-256 해시 (16진수 소문자 64자). */
	public static String hash(String url) {
		return sha256(normalize(url));
	}

	/**
	 * URL을 정규화한다.
	 *
	 * @throws IllegalArgumentException http 또는 https URL이 아닌 경우
	 */
	public static String normalize(String url) {
		if (url == null || url.isBlank()) {
			throw new IllegalArgumentException("URL이 비어 있습니다.");
		}
		String trimmed = url.strip();

		int schemeEnd = trimmed.indexOf(SCHEME_SEPARATOR);
		if (schemeEnd < 0) {
			throw new IllegalArgumentException("http 또는 https URL이어야 합니다: " + url);
		}
		String scheme = trimmed.substring(0, schemeEnd).toLowerCase(Locale.ROOT);
		if (!scheme.equals("http") && !scheme.equals("https")) {
			throw new IllegalArgumentException("http 또는 https URL이어야 합니다: " + url);
		}

		String rest = trimmed.substring(schemeEnd + SCHEME_SEPARATOR.length());
		int authorityEnd = indexOfAny(rest, "/?#");
		String authority = rest.substring(0, authorityEnd);
		String afterAuthority = rest.substring(authorityEnd);

		int pathEnd = indexOfAny(afterAuthority, "?#");
		String path = removeTrailingSlashes(afterAuthority.substring(0, pathEnd));
		String queryAndFragment = afterAuthority.substring(pathEnd);

		return scheme + SCHEME_SEPARATOR + lowerCaseHost(authority) + path + queryAndFragment;
	}

	/** userinfo(아이디:비밀번호@)는 대소문자를 구분하므로 호스트 부분만 소문자로 바꾼다. */
	private static String lowerCaseHost(String authority) {
		int userInfoEnd = authority.lastIndexOf('@');
		String userInfo = authority.substring(0, userInfoEnd + 1);
		String hostAndPort = authority.substring(userInfoEnd + 1);
		return userInfo + hostAndPort.toLowerCase(Locale.ROOT);
	}

	private static String removeTrailingSlashes(String path) {
		int end = path.length();
		while (end > 0 && path.charAt(end - 1) == '/') {
			end--;
		}
		return path.substring(0, end);
	}

	/** chars 중 하나가 처음 나오는 위치. 없으면 문자열 길이. */
	private static int indexOfAny(String text, String chars) {
		for (int i = 0; i < text.length(); i++) {
			if (chars.indexOf(text.charAt(i)) >= 0) {
				return i;
			}
		}
		return text.length();
	}

	private static String sha256(String text) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			// 모든 JVM은 SHA-256을 지원해야 하므로 발생하지 않는다
			throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
		}
	}
}

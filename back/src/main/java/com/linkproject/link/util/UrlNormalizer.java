package com.linkproject.link.util;

import java.net.IDN;
import java.util.Locale;

/**
 * 링크 URL 형식 검사. http·https 주소이고 호스트가 올바른지만 확인하고, URL은 바꾸지 않는다.
 * 형식이 잘못되면 IllegalArgumentException을 던지므로, 호출하는 쪽에서 INVALID_URL(40030)로 바꾼다.
 */
public final class UrlNormalizer {

	private static final String SCHEME_SEPARATOR = "://";

	private UrlNormalizer() {
	}

	/** @throws IllegalArgumentException http·https URL이 아니거나, 도메인으로 쓸 수 없는 호스트인 경우 (예: a..b.com) */
	public static void validate(String url) {
		if (url == null || url.isBlank()) {
			throw new IllegalArgumentException("URL이 비어 있습니다.");
		}
		String trimmed = url.strip();
		int schemeEnd = trimmed.indexOf(SCHEME_SEPARATOR);
		String scheme = schemeEnd < 0 ? "" : trimmed.substring(0, schemeEnd).toLowerCase(Locale.ROOT);
		if (!scheme.equals("http") && !scheme.equals("https")) {
			throw new IllegalArgumentException("http 또는 https URL이어야 합니다: " + url);
		}
		String rest = trimmed.substring(schemeEnd + SCHEME_SEPARATOR.length());
		validateHost(rest.substring(0, indexOfAny(rest, "/?#")));
	}

	private static void validateHost(String authority) {
		String hostAndPort = authority.substring(authority.lastIndexOf('@') + 1);
		// IPv6([::1]:8080)는 대괄호 안의 :를 포트 구분자로 보지 않는다
		int portStart = hostAndPort.lastIndexOf(':');
		if (portStart < hostAndPort.lastIndexOf(']')) {
			portStart = -1;
		}
		String host = portStart < 0 ? hostAndPort : hostAndPort.substring(0, portStart);
		if (host.isEmpty()) {
			throw new IllegalArgumentException("호스트가 없는 URL입니다.");
		}
		if (!host.startsWith("[")) {
			IDN.toASCII(host, IDN.ALLOW_UNASSIGNED);
		}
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
}

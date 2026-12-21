package com.linkproject.link.util;

import java.net.IDN;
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
 * <p>같은 주소를 다르게 적은 경우도 같은 해시가 되도록 표기를 한 가지로 맞춘다 (RFC 3986 6.2.2).
 * <ul>
 *   <li>한글 도메인은 퓨니코드로: {@code 예시.kr} → {@code xn--vv4b11d.kr}</li>
 *   <li>경로·쿼리·프래그먼트의 한글·공백 등은 UTF-8 퍼센트 인코딩으로: {@code /공지} → {@code /%EA%B3%B5%EC%A7%80}</li>
 *   <li>퍼센트 인코딩의 16진수는 대문자로: {@code %ea} → {@code %EA}</li>
 *   <li>인코딩할 필요가 없는 문자(영문·숫자·{@code -._~})는 디코딩: {@code %41} → {@code A}</li>
 * </ul>
 * {@code #} 뒤 부분과 기본 포트(:443 등)는 명세에 없어 그대로 둔다.
 *
 * <p>예: {@code " HTTPS://Spring.IO/blog/ "}와 {@code "https://spring.io/blog"}는 같은 해시가 된다.
 * 형식이 잘못된 URL은 IllegalArgumentException을 던지므로, 호출하는 쪽에서 INVALID_URL(40030)로 바꾼다.
 */
public final class UrlNormalizer {

	private static final String SCHEME_SEPARATOR = "://";
	/** RFC 3986 reserved 문자. URL 구조를 나누는 의미가 있어 인코딩하지 않는다 */
	private static final String RESERVED = ":/?#[]@!$&'()*+,;=";
	private static final String HEX_DIGITS = "0123456789ABCDEF";

	private UrlNormalizer() {
	}

	/**
	 * 정규화한 URL의 SHA-256 해시 (16진수 소문자 64자).
	 *
	 * @throws IllegalArgumentException http·https URL이 아니거나, 도메인으로 쓸 수 없는 호스트인 경우 (예: a..b.com)
	 */
	public static String hash(String url) {
		return sha256(normalize(url));
	}

	/**
	 * URL을 정규화한다.
	 *
	 * @throws IllegalArgumentException http·https URL이 아니거나, 도메인으로 쓸 수 없는 호스트인 경우 (예: a..b.com)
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
		String path = removeTrailingSlashes(normalizeEncoding(afterAuthority.substring(0, pathEnd)));
		String queryAndFragment = normalizeEncoding(afterAuthority.substring(pathEnd));

		return scheme + SCHEME_SEPARATOR + normalizeAuthority(authority) + path + queryAndFragment;
	}

	/**
	 * 호스트를 퓨니코드·소문자로 바꾼다. userinfo(아이디:비밀번호@)는 대소문자를 구분하므로 그대로 둔다.
	 *
	 * @throws IllegalArgumentException 도메인으로 쓸 수 없는 호스트인 경우
	 */
	private static String normalizeAuthority(String authority) {
		int userInfoEnd = authority.lastIndexOf('@');
		String userInfo = authority.substring(0, userInfoEnd + 1);
		String hostAndPort = authority.substring(userInfoEnd + 1);

		// IPv6([::1]:8080)는 대괄호 안의 :를 포트 구분자로 보지 않는다
		int portStart = hostAndPort.lastIndexOf(':');
		if (portStart < hostAndPort.lastIndexOf(']')) {
			portStart = -1;
		}
		String host = portStart < 0 ? hostAndPort : hostAndPort.substring(0, portStart);
		if (host.isEmpty()) {
			throw new IllegalArgumentException("호스트가 없는 URL입니다.");
		}
		String port = portStart < 0 ? "" : hostAndPort.substring(portStart);

		String asciiHost = host.startsWith("[") ? host : IDN.toASCII(host, IDN.ALLOW_UNASSIGNED);
		return userInfo + asciiHost.toLowerCase(Locale.ROOT) + port;
	}

	/** 퍼센트 인코딩을 한 가지 표기로 맞춘다 (클래스 설명 참고). URL 구분 문자(/?#&= 등)는 그대로 둔다. */
	private static String normalizeEncoding(String text) {
		StringBuilder result = new StringBuilder(text.length());
		int index = 0;
		while (index < text.length()) {
			char ch = text.charAt(index);
			if (ch == '%' && index + 2 < text.length()
				&& isHex(text.charAt(index + 1)) && isHex(text.charAt(index + 2))) {
				char decoded = (char)Integer.parseInt(text.substring(index + 1, index + 3), 16);
				if (isUnreserved(decoded)) {
					result.append(decoded);
				} else {
					result.append('%').append(text.substring(index + 1, index + 3).toUpperCase(Locale.ROOT));
				}
				index += 3;
			} else if (ch < 0x80 && ch != '%' && (isUnreserved(ch) || RESERVED.indexOf(ch) >= 0)) {
				result.append(ch);
				index++;
			} else {
				// 한글·공백·잘못 쓴 % 등은 UTF-8 바이트로 인코딩한다 (서로게이트 쌍은 한 글자로 처리)
				int codePoint = text.codePointAt(index);
				for (byte oneByte : new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8)) {
					result.append('%')
						.append(HEX_DIGITS.charAt((oneByte >> 4) & 0xF))
						.append(HEX_DIGITS.charAt(oneByte & 0xF));
				}
				index += Character.charCount(codePoint);
			}
		}
		return result.toString();
	}

	private static boolean isUnreserved(char ch) {
		return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
			|| ch == '-' || ch == '.' || ch == '_' || ch == '~';
	}

	private static boolean isHex(char ch) {
		return HEX_DIGITS.indexOf(Character.toUpperCase(ch)) >= 0;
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

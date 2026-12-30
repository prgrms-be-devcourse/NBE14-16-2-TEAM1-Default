package com.linkproject.link.preview;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;

/**
 * 사용자가 입력한 URL(또는 리다이렉트 Location)을 요청할 수 있는 ASCII URI로 바꾼다.
 *
 * <p>링크 저장(UrlNormalizer, #9)은 URL을 문자열 그대로 받으므로, 같은 URL을 가져오기에서도 받아야 한다.
 * <ul>
 *   <li>호스트: 한글 도메인은 퓨니코드로 (한글도메인.kr → xn--...)</li>
 *   <li>경로·쿼리·조각: URI에 쓸 수 없는 문자(공백, |, 한글, [ ] 등)만 UTF-8 퍼센트 인코딩.
 *   이미 인코딩된 %XX는 그대로 둬서 두 번 인코딩하지 않는다</li>
 * </ul>
 * http·https 여부와 내부 주소 검사는 {@link UrlSafetyChecker}가 한다.
 */
final class RequestUri {

	private static final String SCHEME_SEPARATOR = "://";
	/** 경로·쿼리·조각에 그대로 둘 수 있는 ASCII 문자 (RFC 3986 unreserved·sub-delims와 : / ? # @). */
	private static final String ALLOWED_SYMBOLS = "-._~!$&'()*+,;=:/?#@";

	private RequestUri() {
	}

	/** 절대 URL이면 호스트까지 바꾸고, 상대 경로(리다이렉트)면 문자만 인코딩한다. */
	static URI parse(String url) throws URISyntaxException {
		String trimmed = url.strip();
		int schemeEnd = trimmed.indexOf(SCHEME_SEPARATOR);
		if (schemeEnd < 0 || trimmed.substring(0, schemeEnd).contains("/")) {
			return new URI(encode(trimmed));
		}
		String scheme = trimmed.substring(0, schemeEnd);
		String rest = trimmed.substring(schemeEnd + SCHEME_SEPARATOR.length());
		int authorityEnd = indexOfAny(rest, "/?#");
		String authority = toAsciiAuthority(rest.substring(0, authorityEnd));
		return new URI(scheme + SCHEME_SEPARATOR + authority + encode(rest.substring(authorityEnd)));
	}

	/** 아이디:비밀번호@호스트:포트 중 호스트만 퓨니코드로 바꾼다. IPv6 리터럴([...])은 그대로 둔다. */
	private static String toAsciiAuthority(String authority) {
		int userInfoEnd = authority.lastIndexOf('@');
		String userInfo = authority.substring(0, userInfoEnd + 1);
		String hostAndPort = authority.substring(userInfoEnd + 1);
		if (hostAndPort.startsWith("[")) {
			return encode(userInfo) + hostAndPort;
		}
		int portStart = hostAndPort.lastIndexOf(':');
		String host = portStart < 0 ? hostAndPort : hostAndPort.substring(0, portStart);
		String port = portStart < 0 ? "" : hostAndPort.substring(portStart);
		return encode(userInfo) + IDN.toASCII(host) + port;
	}

	private static String encode(String text) {
		StringBuilder builder = new StringBuilder(text.length());
		text.codePoints().forEach(codePoint -> {
			if (codePoint < 0x80 && isAllowed((char)codePoint)) {
				builder.append((char)codePoint);
				return;
			}
			for (byte value : Character.toString(codePoint).getBytes(StandardCharsets.UTF_8)) {
				builder.append('%').append(String.format("%02X", value & 0xFF));
			}
		});
		return keepEncodedPercents(builder.toString());
	}

	private static boolean isAllowed(char character) {
		return character >= 'a' && character <= 'z'
				|| character >= 'A' && character <= 'Z'
				|| character >= '0' && character <= '9'
				|| ALLOWED_SYMBOLS.indexOf(character) >= 0;
	}

	/** 원래 %XX였던 부분은 위에서 %25XX가 됐으므로 되돌린다 (두 번 인코딩하지 않기). 혼자 있는 %는 %25로 남는다. */
	private static String keepEncodedPercents(String encoded) {
		return encoded.replaceAll("%25([0-9A-Fa-f]{2})", "%$1");
	}

	private static int indexOfAny(String text, String chars) {
		for (int i = 0; i < text.length(); i++) {
			if (chars.indexOf(text.charAt(i)) >= 0) {
				return i;
			}
		}
		return text.length();
	}
}

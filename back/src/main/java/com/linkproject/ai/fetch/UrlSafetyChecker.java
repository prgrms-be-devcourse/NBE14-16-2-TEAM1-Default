package com.linkproject.ai.fetch;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

/**
 * 서버가 대신 요청할 주소가 안전한지 검사한다 (SSRF 방지, 기능 명세 F-AI-01·D-25).
 *
 * <ul>
 *   <li>http, https만 허용</li>
 *   <li>호스트를 IP로 바꿔서, 하나라도 내부 주소(localhost, 사설 IP, 링크 로컬 등)면 차단</li>
 * </ul>
 *
 * <p>리다이렉트로 이동하는 주소도 PageFetcher가 이동할 때마다 다시 검사한다.
 * 한계: 검사한 뒤 실제 요청할 때 DNS 답이 바뀌는 공격(DNS rebinding)까지는 막지 못한다.
 */
@Component
public class UrlSafetyChecker {

	private final HostResolver hostResolver;
	private final Predicate<InetAddress> blockedAddress;

	public UrlSafetyChecker() {
		this(InetAddress::getAllByName, UrlSafetyChecker::isInternalAddress);
	}

	/** 테스트에서 DNS 조회와 차단 기준을 바꿔 끼우려고 둔 생성자. */
	UrlSafetyChecker(HostResolver hostResolver, Predicate<InetAddress> blockedAddress) {
		this.hostResolver = hostResolver;
		this.blockedAddress = blockedAddress;
	}

	/** 안전하면 빈 값, 아니면 실패 사유. */
	public Optional<PageFetchFailure> check(URI uri) {
		String scheme = uri.getScheme();
		if (scheme == null || !isHttp(scheme.toLowerCase(Locale.ROOT)) || uri.getHost() == null) {
			return Optional.of(PageFetchFailure.INVALID_URL);
		}
		InetAddress[] addresses;
		try {
			addresses = hostResolver.resolve(uri.getHost());
		} catch (UnknownHostException exception) {
			return Optional.of(PageFetchFailure.UNKNOWN_HOST);
		}
		for (InetAddress address : addresses) {
			if (blockedAddress.test(address)) {
				return Optional.of(PageFetchFailure.BLOCKED_ADDRESS);
			}
		}
		return Optional.empty();
	}

	private static boolean isHttp(String scheme) {
		return "http".equals(scheme) || "https".equals(scheme);
	}

	/** 외부 인터넷이 아닌 주소. IPv4가 담긴 IPv6(::ffff:127.0.0.1)는 InetAddress가 IPv4로 바꿔 준다. */
	public static boolean isInternalAddress(InetAddress address) {
		if (address.isAnyLocalAddress()            // 0.0.0.0, ::
				|| address.isLoopbackAddress()     // 127.0.0.0/8, ::1
				|| address.isSiteLocalAddress()    // 10/8, 172.16/12, 192.168/16
				|| address.isLinkLocalAddress()    // 169.254/16(클라우드 메타데이터 포함), fe80::/10
				|| address.isMulticastAddress()) {
			return true;
		}
		byte[] bytes = address.getAddress();
		if (address instanceof Inet4Address) {
			int first = bytes[0] & 0xFF;
			int second = bytes[1] & 0xFF;
			return first == 0                                     // 0.0.0.0/8
					|| first == 100 && second >= 64 && second <= 127   // 100.64/10 통신사 내부망
					|| first == 255;                              // 브로드캐스트
		}
		if (address instanceof Inet6Address) {
			return (bytes[0] & 0xFE) == 0xFC;                     // fc00::/7 IPv6 사설 주소
		}
		return false;
	}

	/** 호스트 이름을 IP로 바꾼다. 기본은 시스템 DNS. */
	@FunctionalInterface
	interface HostResolver {
		InetAddress[] resolve(String host) throws UnknownHostException;
	}
}

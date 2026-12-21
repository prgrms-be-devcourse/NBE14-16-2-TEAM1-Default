package com.linkproject.ai.fetch;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

/**
 * 서버가 대신 요청할 주소가 안전한지 검사한다 (SSRF 방지, 기능 명세 F-AI-01·D-25).
 *
 * <ul>
 *   <li>http, https만 허용</li>
 *   <li>호스트를 IP로 바꿔서, 하나라도 내부·예약 주소면 차단. IPv6 안에 IPv4가 담긴 형식은 꺼내서 같은 기준으로 검사</li>
 *   <li>DNS 조회에도 남은 시간 제한을 건다 ({@link InetAddress#getAllByName}은 시간 제한을 줄 수 없어 별도 스레드에서 기다린다)</li>
 * </ul>
 *
 * <p>리다이렉트로 이동하는 주소도 PageFetcher가 이동할 때마다 다시 검사한다.
 * 한계: 검사한 뒤 실제 요청할 때 DNS 답이 바뀌는 공격(DNS rebinding)까지는 막지 못한다.
 */
@Component
public class UrlSafetyChecker {

	/** DNS 조회를 기다리는 스레드. 시간이 지나도 조회 자체는 멈출 수 없어서, 남아도 부담이 없는 가상 스레드를 쓴다. */
	private static final ExecutorService DNS_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

	private static final byte[] NAT64_PREFIX = {0x00, 0x64, (byte)0xFF, (byte)0x9B, 0, 0, 0, 0, 0, 0, 0, 0};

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

	/** 시간 제한 없이 검사한다. 안전하면 빈 값, 아니면 실패 사유. */
	public Optional<PageFetchFailure> check(URI uri) {
		return check(uri, null);
	}

	/** DNS 조회를 timeout 안에 끝내지 못하면 TIMEOUT. timeout이 null이면 제한 없음. */
	public Optional<PageFetchFailure> check(URI uri, Duration timeout) {
		String scheme = uri.getScheme();
		if (scheme == null || !isHttp(scheme.toLowerCase(Locale.ROOT)) || uri.getHost() == null) {
			return Optional.of(PageFetchFailure.INVALID_URL);
		}
		InetAddress[] addresses;
		try {
			addresses = resolve(uri.getHost(), timeout);
		} catch (UnknownHostException exception) {
			return Optional.of(PageFetchFailure.UNKNOWN_HOST);
		} catch (TimeoutException exception) {
			return Optional.of(PageFetchFailure.TIMEOUT);
		}
		for (InetAddress address : addresses) {
			if (blockedAddress.test(address)) {
				return Optional.of(PageFetchFailure.BLOCKED_ADDRESS);
			}
		}
		return Optional.empty();
	}

	private InetAddress[] resolve(String host, Duration timeout) throws UnknownHostException, TimeoutException {
		if (timeout == null) {
			return hostResolver.resolve(host);
		}
		Future<InetAddress[]> future = DNS_EXECUTOR.submit(() -> hostResolver.resolve(host));
		try {
			return future.get(Math.max(timeout.toMillis(), 1), TimeUnit.MILLISECONDS);
		} catch (ExecutionException exception) {
			if (exception.getCause() instanceof UnknownHostException unknownHost) {
				throw unknownHost;
			}
			throw new UnknownHostException(host);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			future.cancel(true);
			throw new TimeoutException("DNS 조회 중 중단: " + host);
		} catch (TimeoutException exception) {
			future.cancel(true);
			throw exception;
		}
	}

	private static boolean isHttp(String scheme) {
		return "http".equals(scheme) || "https".equals(scheme);
	}

	/**
	 * 외부 인터넷의 일반 주소가 아니면 true.
	 * IPv4가 담긴 IPv6 형식(::a.b.c.d, ::ffff:0:a.b.c.d, NAT64 64:ff9b::/96, 6to4 2002::/16)은 IPv4를 꺼내 같은 기준으로 검사한다.
	 * ::ffff:a.b.c.d는 InetAddress가 처음부터 IPv4로 바꿔 준다.
	 */
	public static boolean isInternalAddress(InetAddress address) {
		if (address.isAnyLocalAddress()            // 0.0.0.0, ::
				|| address.isLoopbackAddress()     // 127.0.0.0/8, ::1
				|| address.isSiteLocalAddress()    // 10/8, 172.16/12, 192.168/16, fec0::/10
				|| address.isLinkLocalAddress()    // 169.254/16(클라우드 메타데이터 포함), fe80::/10
				|| address.isMulticastAddress()) {
			return true;
		}
		byte[] bytes = address.getAddress();
		if (address instanceof Inet4Address) {
			return isReservedIpv4(bytes);
		}
		if (address instanceof Inet6Address) {
			byte[] embedded = embeddedIpv4(bytes);
			if (embedded != null) {
				return isInternalAddress(toIpv4(embedded));
			}
			return isReservedIpv6(bytes);
		}
		return false;
	}

	private static boolean isReservedIpv4(byte[] bytes) {
		int first = bytes[0] & 0xFF;
		int second = bytes[1] & 0xFF;
		int third = bytes[2] & 0xFF;
		return first == 0                                          // 0.0.0.0/8
				|| first == 100 && second >= 64 && second <= 127   // 100.64/10 통신사 내부망
				|| first == 192 && second == 0 && third == 0       // 192.0.0.0/24 프로토콜 할당
				|| first == 192 && second == 0 && third == 2       // 192.0.2.0/24 문서용
				|| first == 198 && (second == 18 || second == 19)  // 198.18/15 벤치마크
				|| first == 198 && second == 51 && third == 100    // 198.51.100.0/24 문서용
				|| first == 203 && second == 0 && third == 113     // 203.0.113.0/24 문서용
				|| first >= 240;                                   // 240/4 예약, 255.255.255.255 브로드캐스트
	}

	private static boolean isReservedIpv6(byte[] bytes) {
		int first = bytes[0] & 0xFF;
		int second = bytes[1] & 0xFF;
		return (first & 0xFE) == 0xFC                              // fc00::/7 IPv6 사설 주소
				|| first == 0x20 && second == 0x01 && bytes[2] == 0 && bytes[3] == 0 // 2001::/32 Teredo 터널
				|| first == 0x20 && second == 0x01 && bytes[2] == 0x0D && (bytes[3] & 0xFF) == 0xB8 // 2001:db8::/32 문서용
				|| first == 0x00 && second == 0x64 && (bytes[2] & 0xFF) == 0xFF && (bytes[3] & 0xFF) == 0x9B
					&& bytes[4] == 0 && bytes[5] == 1;             // 64:ff9b:1::/48 내부용 NAT64
	}

	/** IPv6 안에 담긴 IPv4(4바이트). 해당 형식이 아니면 null. */
	private static byte[] embeddedIpv4(byte[] bytes) {
		boolean firstEightZero = allZero(bytes, 0, 8);
		if (firstEightZero && allZero(bytes, 8, 12)) {
			return Arrays.copyOfRange(bytes, 12, 16);              // ::a.b.c.d IPv4 호환 (::/96)
		}
		if (firstEightZero && (bytes[8] & 0xFF) == 0xFF && (bytes[9] & 0xFF) == 0xFF
				&& bytes[10] == 0 && bytes[11] == 0) {
			return Arrays.copyOfRange(bytes, 12, 16);              // ::ffff:0:a.b.c.d IPv4 변환
		}
		if (Arrays.equals(bytes, 0, 12, NAT64_PREFIX, 0, 12)) {
			return Arrays.copyOfRange(bytes, 12, 16);              // 64:ff9b::a.b.c.d NAT64
		}
		if ((bytes[0] & 0xFF) == 0x20 && bytes[1] == 0x02) {
			return Arrays.copyOfRange(bytes, 2, 6);                // 2002:aabb:ccdd:: 6to4
		}
		return null;
	}

	private static boolean allZero(byte[] bytes, int from, int to) {
		for (int i = from; i < to; i++) {
			if (bytes[i] != 0) {
				return false;
			}
		}
		return true;
	}

	private static InetAddress toIpv4(byte[] bytes) {
		try {
			return InetAddress.getByAddress(bytes);
		} catch (UnknownHostException exception) {
			// 4바이트를 넘기므로 발생하지 않는다
			throw new IllegalStateException(exception);
		}
	}

	/** 호스트 이름을 IP로 바꾼다. 기본은 시스템 DNS. */
	@FunctionalInterface
	interface HostResolver {
		InetAddress[] resolve(String host) throws UnknownHostException;
	}
}

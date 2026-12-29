package com.linkproject.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.token.TokenHasher;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 롤백과 동시 요청까지 확인하려고 테스트에 @Transactional을 붙이지 않는다. */
@SpringBootTest
class RefreshTokenServiceTest {

	@Autowired
	private AuthService authService;

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private TokenHasher tokenHasher;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private EntityManager entityManager;

	private Member member;

	@BeforeEach
	void setUp() {
		member = memberRepository.save(Member.create("user@example.com", "{bcrypt}hash", "링크왕"));
	}

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	private RefreshToken find(String token) {
		return refreshTokenRepository.findByTokenHash(tokenHasher.hash(token)).orElseThrow();
	}

	@Test
	void 발급하면_원문이_아닌_해시와_7일_뒤_만료_시각을_저장한다() {
		LocalDateTime before = LocalDateTime.now().minusSeconds(1);

		String token = refreshTokenService.issue(member);

		RefreshToken saved = find(token);
		assertThat(saved.getTokenHash()).hasSize(64).isNotEqualTo(token);
		assertThat(saved.getMember().getId()).isEqualTo(member.getId());
		assertThat(saved.getExpiresAt()).isBetween(before.plusDays(7), LocalDateTime.now().plusDays(7).plusSeconds(1));
		assertThat(saved.getRevokedAt()).isNull();
		assertThat(saved.getFamilyId()).hasSize(36);
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getUpdatedAt()).isNotNull();
	}

	@Test
	void 발급할_때마다_토큰이_다르고_이전_토큰은_그대로_남는다() {
		String phone = refreshTokenService.issue(member);
		String laptop = refreshTokenService.issue(member);

		assertThat(phone).isNotEqualTo(laptop);
		assertThat(find(phone).getRevokedAt()).isNull();
		assertThat(find(laptop).getRevokedAt()).isNull();
	}

	@Test
	void 재발급하면_이전_토큰은_폐기하고_새_토큰을_준다() {
		String old = refreshTokenService.issue(member);

		IssuedTokens issued = authService.refresh(old);

		assertThat(issued.refreshToken()).isNotEqualTo(old);
		assertThat(jwtTokenProvider.getMemberId(issued.accessToken())).isEqualTo(member.getId());
		assertThat(find(old).getRevokedAt()).isNotNull();
		assertThat(find(issued.refreshToken()).getRevokedAt()).isNull();
		Member refreshed = memberRepository.findById(member.getId()).orElseThrow();
		assertThat(refreshed.getLastAccessAt()).isNotNull();
		assertThat(refreshed.getLastLoginAt()).isNull();
	}

	@Test
	void 재발급을_이어_가도_family_id가_같고_기기마다_다르다() {
		String phone = refreshTokenService.issue(member);
		String laptop = refreshTokenService.issue(member);

		String second = authService.refresh(phone).refreshToken();
		String third = authService.refresh(second).refreshToken();

		String familyId = find(phone).getFamilyId();
		assertThat(find(second).getFamilyId()).isEqualTo(familyId);
		assertThat(find(third).getFamilyId()).isEqualTo(familyId);
		assertThat(find(laptop).getFamilyId()).isNotEqualTo(familyId);
	}

	@Test
	void 토큰을_폐기하면_수정_시각도_바뀐다() {
		String old = refreshTokenService.issue(member);
		LocalDateTime issuedAt = find(old).getUpdatedAt();

		authService.refresh(old);

		RefreshToken revoked = find(old);
		assertThat(revoked.getUpdatedAt()).isAfter(issuedAt).isEqualTo(revoked.getRevokedAt());
	}

	@Test
	void 두_기기에서_각각_재발급할_수_있다() {
		String phone = refreshTokenService.issue(member);
		String laptop = refreshTokenService.issue(member);

		String newPhone = authService.refresh(phone).refreshToken();
		String newLaptop = authService.refresh(laptop).refreshToken();

		assertThatCode(() -> authService.refresh(newPhone)).doesNotThrowAnyException();
		assertThatCode(() -> authService.refresh(newLaptop)).doesNotThrowAnyException();
	}

	@Test
	void 폐기된_토큰이_다시_오면_모든_기기의_토큰을_지우고_다른_회원은_그대로_둔다() {
		Member other = memberRepository.save(Member.create("other@example.com", "{bcrypt}hash", "다른이"));
		String otherToken = refreshTokenService.issue(other);
		String stolen = refreshTokenService.issue(member);
		String laptop = refreshTokenService.issue(member);
		String current = authService.refresh(stolen).refreshToken();

		assertRefreshFails(stolen, AuthErrorCode.REFRESH_TOKEN_REUSED);

		// 에러로 응답해도 삭제는 롤백되지 않는다
		assertThat(refreshTokenRepository.findAll()).extracting(RefreshToken::getTokenHash)
			.containsExactly(tokenHasher.hash(otherToken));
		assertRefreshFails(current, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails(laptop, AuthErrorCode.INVALID_REFRESH_TOKEN);
	}

	@Test
	void 재사용_감지_후_다시_로그인하면_다른_기기의_옛_토큰이_새_로그인을_끊지_않는다() {
		String stolen = refreshTokenService.issue(member);
		String phone = refreshTokenService.issue(member);
		authService.refresh(stolen);
		assertRefreshFails(stolen, AuthErrorCode.REFRESH_TOKEN_REUSED);
		String newLogin = refreshTokenService.issue(member);

		assertRefreshFails(phone, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails(stolen, AuthErrorCode.INVALID_REFRESH_TOKEN);

		assertThatCode(() -> authService.refresh(newLogin)).doesNotThrowAnyException();
	}

	@Test
	void 없거나_등록되지_않은_토큰은_INVALID_REFRESH_TOKEN이다() {
		assertRefreshFails(null, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails("", AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails("unknown", AuthErrorCode.INVALID_REFRESH_TOKEN);
	}

	@Test
	void 만료된_토큰은_폐기_여부와_관계없이_INVALID_REFRESH_TOKEN이다() {
		String laptop = refreshTokenService.issue(member);
		saveExpired("expired");
		refreshTokenRepository.save(revoked(saveExpired("expired-revoked")));

		assertRefreshFails("expired", AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails("expired-revoked", AuthErrorCode.INVALID_REFRESH_TOKEN);

		assertThatCode(() -> authService.refresh(laptop)).doesNotThrowAnyException();
	}

	@Test
	void 정지_회원은_USER_SUSPENDED이고_토큰은_폐기하지_않는다() {
		String token = refreshTokenService.issue(member);
		changeStatus(MemberStatus.SUSPENDED);

		assertRefreshFails(token, AuthErrorCode.USER_SUSPENDED);

		assertThat(find(token).getRevokedAt()).isNull();
	}

	@Test
	void 탈퇴_유예_회원은_정지됐어도_WITHDRAWAL_PENDING이고_토큰은_폐기하지_않는다() {
		String token = refreshTokenService.issue(member);
		ReflectionTestUtils.setField(member, "withdrawnAt", LocalDateTime.now());
		changeStatus(MemberStatus.SUSPENDED);

		assertRefreshFails(token, AuthErrorCode.WITHDRAWAL_PENDING);

		assertThat(find(token).getRevokedAt()).isNull();
	}

	@Test
	void 로그아웃하면_그_기기의_토큰만_모두_지운다() {
		String phone = refreshTokenService.issue(member);
		String current = authService.refresh(phone).refreshToken();
		String laptop = refreshTokenService.issue(member);

		authService.logout(current);

		assertThat(refreshTokenRepository.findAll()).extracting(RefreshToken::getTokenHash)
			.containsExactly(tokenHasher.hash(laptop));
		// 지운 토큰이 다시 와도 재사용으로 보지 않아 다른 기기의 로그인이 유지된다
		assertRefreshFails(phone, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertRefreshFails(current, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThatCode(() -> authService.refresh(laptop)).doesNotThrowAnyException();
	}

	@Test
	void 폐기된_토큰으로_로그아웃해도_탈취로_보지_않고_그_기기만_로그아웃한다() {
		String used = refreshTokenService.issue(member);
		String current = authService.refresh(used).refreshToken();
		String laptop = refreshTokenService.issue(member);

		authService.logout(used);

		assertRefreshFails(current, AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThatCode(() -> authService.refresh(laptop)).doesNotThrowAnyException();
	}

	@Test
	void 만료된_토큰으로도_로그아웃하고_지울_토큰이_없어도_성공한다() {
		String laptop = refreshTokenService.issue(member);
		saveExpired("expired");

		for (String token : new String[] {"expired", "expired", "unknown", "", null}) {
			assertThatCode(() -> authService.logout(token)).doesNotThrowAnyException();
		}

		assertThat(refreshTokenRepository.findAll()).extracting(RefreshToken::getTokenHash)
			.containsExactly(tokenHasher.hash(laptop));
	}

	@Test
	void 정지된_회원도_로그아웃할_수_있다() {
		String token = refreshTokenService.issue(member);
		changeStatus(MemberStatus.SUSPENDED);

		authService.logout(token);

		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 재발급_중에_로그아웃하면_방금_만든_토큰까지_지운다() throws Exception {
		String token = refreshTokenService.issue(member);

		runWhile(() -> authService.refresh(token), () -> {
			authService.logout(token);
			return null;
		});

		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 로그아웃_중에_재발급하면_재사용이_아니라_INVALID_REFRESH_TOKEN이다() throws Exception {
		String token = refreshTokenService.issue(member);

		ErrorCode result = refreshWhile(() -> authService.logout(token), token);

		assertThat(result).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 같은_토큰으로_동시에_요청하면_하나만_성공하고_나머지는_재사용이다() throws Exception {
		String token = refreshTokenService.issue(member);
		CyclicBarrier barrier = new CyclicBarrier(2);
		Callable<ErrorCode> request = () -> {
			barrier.await();
			return refreshAndGetError(token);
		};

		List<ErrorCode> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (Future<ErrorCode> future : executor.invokeAll(List.of(request, request))) {
				results.add(future.get());
			}
		}

		assertThat(results).containsExactlyInAnyOrder(null, AuthErrorCode.REFRESH_TOKEN_REUSED);
		assertThat(refreshTokenRepository.count()).isZero();
	}

	/** 재발급이 커밋되기 전에 재사용을 감지하면, 그 재발급으로 만든 새 토큰까지 지워야 한다 (PR #85 리뷰). */
	@Test
	void 재발급_중에_재사용을_감지하면_방금_만든_토큰까지_지운다() throws Exception {
		String used = refreshTokenService.issue(member);
		String current = authService.refresh(used).refreshToken();

		ErrorCode result = refreshWhile(() -> authService.refresh(current), used);

		assertThat(result).isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSED);
		assertThat(refreshTokenRepository.count()).isZero();
	}

	@Test
	void 재발급_중에_토큰이_지워지면_재사용이_아니라_INVALID_REFRESH_TOKEN이다() throws Exception {
		String token = refreshTokenService.issue(member);

		ErrorCode result = refreshWhile(() -> refreshTokenService.deleteAll(member.getId()), token);

		assertThat(result).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN);
	}

	@Test
	void 재발급_중에_정지되면_새_토큰을_주지_않는다() throws Exception {
		String token = refreshTokenService.issue(member);

		ErrorCode result = refreshWhile(() -> changeStatus(MemberStatus.SUSPENDED), token);

		assertThat(result).isEqualTo(AuthErrorCode.USER_SUSPENDED);
		assertThat(refreshTokenRepository.count()).isEqualTo(1);
	}

	/** action을 실행하고 커밋하기 전에 다른 스레드에서 재발급을 요청한다. 재발급의 에러 코드를 돌려준다 (성공이면 null). */
	private ErrorCode refreshWhile(Runnable action, String token) throws Exception {
		return runWhile(action, () -> refreshAndGetError(token));
	}

	/** action을 실행하고 커밋하기 전에 다른 스레드에서 other를 실행한다. */
	private <T> T runWhile(Runnable action, Callable<T> other) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<T> result = transactionTemplate.execute(status -> {
				action.run();
				entityManager.flush();
				Future<T> future = executor.submit(other);
				sleep(); // 다른 요청이 커밋을 기다리는 지점까지 가게 한다
				return future;
			});
			return result.get();
		}
	}

	private static void sleep() {
		try {
			Thread.sleep(300);
		} catch (InterruptedException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private ErrorCode refreshAndGetError(String token) {
		try {
			authService.refresh(token);
			return null;
		} catch (BusinessException exception) {
			return exception.getErrorCode();
		}
	}

	private RefreshToken saveExpired(String token) {
		return refreshTokenRepository.save(RefreshToken.issue(member, tokenHasher.hash(token),
			LocalDateTime.now().minusDays(7)));
	}

	private RefreshToken revoked(RefreshToken token) {
		ReflectionTestUtils.setField(token, "revokedAt", LocalDateTime.now().minusDays(1));
		return token;
	}

	private void changeStatus(MemberStatus status) {
		ReflectionTestUtils.setField(member, "status", status);
		memberRepository.save(member);
	}

	private void assertRefreshFails(String token, ErrorCode expected) {
		assertThatThrownBy(() -> authService.refresh(token))
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}

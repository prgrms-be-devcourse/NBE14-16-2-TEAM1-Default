package com.linkproject.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmUsage;
import com.linkproject.ai.entity.AiFeature;
import com.linkproject.ai.entity.AiUsageLog;
import com.linkproject.ai.exception.AiErrorCode;
import com.linkproject.ai.repository.AiUsageLogRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #36 완료 조건: Fake로 호출하면 사용량이 기록된다, 한도 경계(10번째 성공, 11번째 429).
 * 시각이 필요한 테스트는 고정 시계로 만든 AiUsageService를 쓴다.
 */
@SpringBootTest
class AiUsageServiceTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	/** 한국 시간 2026-12-21 15:00:00 */
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 15, 0, 0);
	private static final LlmUsage USAGE = new LlmUsage(10, 20);

	@Autowired
	private AiChatService aiChatService;

	@Autowired
	private AiUsageService aiUsageService;

	@Autowired
	private AiUsageLogRepository aiUsageLogRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	private Long me;
	private Long other;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운")).getId();
		other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "다른")).getId();
	}

	@AfterEach
	void tearDown() {
		aiUsageLogRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void Fake로_호출하면_사용량이_기록된다() {
		LlmResponse response = aiChatService.chat(me, AiFeature.ENRICH, List.of(LlmMessage.user("요약해 줘")));

		List<AiUsageLog> logs = aiUsageLogRepository.findAll();
		assertThat(logs).hasSize(1);
		AiUsageLog log = logs.getFirst();
		assertThat(log.getMemberId()).isEqualTo(me);
		assertThat(log.getFeature()).isEqualTo(AiFeature.ENRICH);
		assertThat(log.getPromptTokens()).isEqualTo(response.usage().promptTokens());
		assertThat(log.getCompletionTokens()).isEqualTo(response.usage().completionTokens());
		assertThat(log.getCreatedAt()).isNotNull();
	}

	@Test
	void 회원_없는_호출도_member_id_없이_기록된다() {
		aiChatService.chatWithoutMember(AiFeature.BRIEFING, List.of(LlmMessage.user("오늘 브리핑")));

		assertThat(aiUsageLogRepository.findAll()).singleElement()
				.satisfies(log -> assertThat(log.getMemberId()).isNull());
	}

	@Test
	void 사용량_기록이_실패해도_LLM_답변은_돌려준다() {
		// 없는 회원 ID라 외래 키 제약으로 기록이 실패하는 상황
		LlmResponse response = aiChatService.chat(999_999L, AiFeature.ENRICH, List.of(LlmMessage.user("요약")));

		assertThat(response.content()).isNotBlank();
		assertThat(aiUsageLogRepository.count()).isZero();
	}

	@Test
	void 에이전트는_분당_10번째까지_성공하고_11번째는_429다() {
		AiUsageService service = serviceAt(NOW);
		for (int i = 0; i < 10; i++) {
			service.checkLimit(me, AiFeature.AGENT);
			saveLog(me, AiFeature.AGENT, NOW.minusSeconds(30));
		}

		assertRateLimited(() -> service.checkLimit(me, AiFeature.AGENT));
	}

	@Test
	void 에이전트_분당_한도는_1분이_지나면_다시_쓸_수_있다() {
		saveLogs(me, AiFeature.AGENT, NOW, 10);

		assertRateLimited(() -> serviceAt(NOW.plusSeconds(59)).checkLimit(me, AiFeature.AGENT));
		assertThatCode(() -> serviceAt(NOW.plusSeconds(61)).checkLimit(me, AiFeature.AGENT))
				.doesNotThrowAnyException();
	}

	@Test
	void 에이전트는_하루_100번을_넘으면_분당_한도와_관계없이_429다() {
		saveLogs(me, AiFeature.AGENT, NOW.minusHours(2), 99);

		assertThatCode(() -> serviceAt(NOW).checkLimit(me, AiFeature.AGENT)).doesNotThrowAnyException();
		saveLog(me, AiFeature.AGENT, NOW.minusHours(1));
		assertRateLimited(() -> serviceAt(NOW).checkLimit(me, AiFeature.AGENT));
	}

	@Test
	void 정보_새로고침은_분당_5번째까지_성공하고_6번째는_429다() {
		saveLogs(me, AiFeature.REFRESH, NOW.minusSeconds(10), 4);
		assertThatCode(() -> serviceAt(NOW).checkLimit(me, AiFeature.REFRESH)).doesNotThrowAnyException();

		saveLog(me, AiFeature.REFRESH, NOW.minusSeconds(5));
		assertRateLimited(() -> serviceAt(NOW).checkLimit(me, AiFeature.REFRESH));
	}

	@Test
	void 브리핑은_하루_3번이고_한국_시간_자정에_초기화된다() {
		LocalDateTime lateNight = LocalDateTime.of(2026, 12, 21, 23, 59, 0);
		saveLog(me, AiFeature.BRIEFING, LocalDateTime.of(2026, 12, 21, 0, 0, 0));
		saveLog(me, AiFeature.BRIEFING, LocalDateTime.of(2026, 12, 21, 9, 0, 0));
		saveLog(me, AiFeature.BRIEFING, lateNight);
		saveLog(me, AiFeature.BRIEFING, LocalDateTime.of(2026, 12, 20, 23, 59, 59)); // 어제 기록은 세지 않음

		assertRateLimited(() -> serviceAt(lateNight.plusSeconds(30)).checkLimit(me, AiFeature.BRIEFING));
		assertThatCode(() -> serviceAt(LocalDateTime.of(2026, 12, 22, 0, 0, 1)).checkLimit(me, AiFeature.BRIEFING))
				.doesNotThrowAnyException();
	}

	@Test
	void 자동_보강은_한도가_없다() {
		saveLogs(me, AiFeature.ENRICH, NOW.minusSeconds(10), 50);

		assertThatCode(() -> serviceAt(NOW).checkLimit(me, AiFeature.ENRICH)).doesNotThrowAnyException();
	}

	@Test
	void 다른_회원과_다른_기능의_기록은_세지_않는다() {
		saveLogs(other, AiFeature.REFRESH, NOW.minusSeconds(10), 5);
		saveLogs(me, AiFeature.AGENT, NOW.minusSeconds(10), 10);
		saveLogs(me, AiFeature.ENRICH, NOW.minusSeconds(10), 10);

		assertThatCode(() -> serviceAt(NOW).checkLimit(me, AiFeature.REFRESH)).doesNotThrowAnyException();
	}

	@Test
	void 비회원_요청은_LLM을_부르기_전에_401이다() {
		assertUnauthorized(() -> aiUsageService.checkLimit(null, AiFeature.AGENT));
		assertUnauthorized(() -> aiChatService.chat(null, AiFeature.AGENT, List.of(LlmMessage.user("링크 찾아 줘"))));
		assertUnauthorized(() -> aiChatService.chat(null, AiFeature.REFRESH, List.of(LlmMessage.user("요약"))));

		// LLM을 불렀다면 사용량이 기록됐을 것이다
		assertThat(aiUsageLogRepository.count()).isZero();
	}

	@ParameterizedTest
	@EnumSource(value = AiFeature.class, names = {"AGENT", "REFRESH", "ENRICH"})
	void 회원_없는_호출은_브리핑만_허용한다(AiFeature feature) {
		assertThatThrownBy(() -> aiChatService.chatWithoutMember(feature, List.of(LlmMessage.user("실행"))))
				.isInstanceOf(IllegalArgumentException.class);
		assertThat(aiUsageLogRepository.count()).isZero();
	}

	@Test
	void 호출한_쪽이_롤백돼도_사용량_기록은_남는다() {
		// 자동 보강(#38)이 LLM을 부른 뒤 링크 갱신 중 실패해 롤백되는 상황. LLM 비용은 이미 쓴 것이라 기록은 남아야 한다
		assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
			aiChatService.chat(me, AiFeature.ENRICH, List.of(LlmMessage.user("요약해 줘")));
			throw new IllegalStateException("링크 갱신 실패");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(aiUsageLogRepository.findAll()).singleElement()
				.satisfies(log -> assertThat(log.getMemberId()).isEqualTo(me));
	}

	@Test
	void 기록_시각은_서비스_시계를_따른다() {
		serviceAt(NOW).record(me, AiFeature.REFRESH, USAGE);

		assertThat(aiUsageLogRepository.findAll()).singleElement().satisfies(log -> {
			assertThat(log.getCreatedAt()).isEqualTo(NOW);
			assertThat(log.getPromptTokens()).isEqualTo(10);
			assertThat(log.getCompletionTokens()).isEqualTo(20);
		});
	}

	@Test
	void 한도_초과는_API_명세_값이다() {
		assertThat(AiErrorCode.AI_RATE_LIMITED.getCode()).isEqualTo(42950);
		assertThat(AiErrorCode.AI_RATE_LIMITED.getHttpStatus().value()).isEqualTo(429);
	}

	private AiUsageService serviceAt(LocalDateTime now) {
		Clock clock = Clock.fixed(ZonedDateTime.of(now, SEOUL).toInstant(), SEOUL);
		return new AiUsageService(aiUsageLogRepository, clock);
	}

	private void saveLog(Long memberId, AiFeature feature, LocalDateTime createdAt) {
		aiUsageLogRepository.save(AiUsageLog.of(memberId, feature, USAGE, createdAt));
	}

	private void saveLogs(Long memberId, AiFeature feature, LocalDateTime createdAt, int count) {
		for (int i = 0; i < count; i++) {
			saveLog(memberId, feature, createdAt);
		}
	}

	private static void assertUnauthorized(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call)
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException)exception).getErrorCode())
				.isEqualTo(CommonErrorCode.UNAUTHORIZED);
	}

	private static void assertRateLimited(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
		assertThatThrownBy(call)
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException)exception).getErrorCode())
				.isEqualTo(AiErrorCode.AI_RATE_LIMITED);
	}
}

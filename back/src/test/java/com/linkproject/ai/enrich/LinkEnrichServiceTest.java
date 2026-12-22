package com.linkproject.ai.enrich;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.ai.client.LlmClient;
import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmUsage;
import com.linkproject.ai.entity.AiFeature;
import com.linkproject.ai.exception.AiErrorCode;
import com.linkproject.ai.fetch.PageFetchFailure;
import com.linkproject.ai.fetch.PageFetchResult;
import com.linkproject.ai.fetch.PageFetcher;
import com.linkproject.ai.repository.AiUsageLogRepository;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.EnrichStatus;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.LinkSource;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.link.util.UrlNormalizer;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #38 완료 조건: 성공·페이지 실패·LLM 실패 흐름, 실패해도 링크는 남는다, 사용자가 넣은 제목은 덮어쓰지 않는다,
 * URL을 바꾸면 다시 보강하고 옛 URL의 결과는 버린다.
 * 페이지와 LLM은 가짜로 바꾼다. 보강은 커밋된 데이터로 동작하므로 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class LinkEnrichServiceTest {

	private static final String URL = "https://spring.io/blog";
	private static final String NEW_URL = "https://kotlinlang.org/docs";
	/** 비동기 보강을 기다리는 최대 시간. CI가 느려도 넉넉하게 잡는다. */
	private static final long ASYNC_WAIT_MILLIS = 10_000;
	private static final String ANSWER = """
		{"title": "LLM 제목", "summary": "첫째 줄\\n둘째 줄\\n셋째 줄", "collection": "개발 공부"}
		""";

	@MockitoBean
	private PageFetcher pageFetcher;

	@MockitoBean
	private LlmClient llmClient;

	@MockitoSpyBean
	private LinkEnrichListener linkEnrichListener;

	@Autowired
	private LinkEnrichService linkEnrichService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private AiUsageLogRepository aiUsageLogRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	private Member me;
	private Collection defaultCollection;
	private Collection devCollection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		defaultCollection = collectionRepository.save(Collection.createDefault(me));
		devCollection = collectionRepository.save(Collection.create(me, "개발 공부"));
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", "본문 내용"));
		answer(ANSWER);
	}

	@AfterEach
	void tearDown() {
		aiUsageLogRepository.deleteAllInBatch();
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 성공하면_제목_요약_추천_서랍이_채워지고_DONE이다() {
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
		assertThat(link.getSummary()).isEqualTo("첫째 줄\n둘째 줄\n셋째 줄");
		assertThat(link.getSuggestedCollectionName()).isEqualTo("개발 공부");
		assertThat(link.getEnrichError()).isNull();
		assertThat(link.getCollectionId()).as("서랍은 옮기지 않는다").isEqualTo(defaultCollection.getId());
	}

	@Test
	void 사용자가_넣은_제목은_덮어쓰지_않는다() {
		Long linkId = saveLink("내가 붙인 제목");

		linkEnrichService.enrich(linkId, me.getId());

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("내가 붙인 제목");
	}

	@Test
	void 페이지_제목이_없으면_LLM_제목을_쓴다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("", "본문 내용"));
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		assertThat(linkRepository.findById(linkId).orElseThrow().getTitle()).isEqualTo("LLM 제목");
	}

	@Test
	void 서랍_목록과_페이지_내용을_LLM에_보내고_사용량을_ENRICH로_기록한다() {
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<LlmMessage>> messages = ArgumentCaptor.forClass(List.class);
		verify(llmClient).chat(messages.capture(), anyList());
		assertThat(messages.getValue().getLast().content()).contains("미분류, 개발 공부", URL, "본문 내용");
		assertThat(aiUsageLogRepository.findAll()).singleElement()
			.satisfies(log -> {
				assertThat(log.getMemberId()).isEqualTo(me.getId());
				assertThat(log.getFeature()).isEqualTo(AiFeature.ENRICH);
			});
	}

	@Test
	void 페이지를_못_가져오면_FAILED와_사유가_남고_LLM을_부르지_않는다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.TIMEOUT));
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		assertFailed(linkId, PageFetchFailure.TIMEOUT.getDescription());
		verify(llmClient, never()).chat(anyList(), anyList());
	}

	@Test
	void LLM_호출이_실패하면_FAILED다() {
		when(llmClient.chat(anyList(), anyList())).thenThrow(new BusinessException(AiErrorCode.LLM_UNAVAILABLE));
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		assertFailed(linkId, LinkEnrichService.LLM_FAILED);
	}

	@Test
	void LLM_답변을_읽을_수_없으면_FAILED다() {
		answer("[Fake 응답] 요약해 줘");
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId, me.getId());

		assertFailed(linkId, LinkEnrichService.BAD_ANSWER);
	}

	@Test
	void 다시_성공하면_이전_실패_사유를_지운다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.HTTP_ERROR));
		Long linkId = saveLink(null);
		linkEnrichService.enrich(linkId, me.getId());
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", "본문 내용"));

		linkEnrichService.enrich(linkId, me.getId());

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getEnrichError()).isNull();
	}

	@Test
	void 삭제된_링크는_아무것도_하지_않는다() {
		linkEnrichService.enrich(Long.MAX_VALUE, me.getId());

		verify(pageFetcher, never()).fetch(anyString());
	}

	@Test
	void 링크를_저장하면_커밋_뒤_비동기로_보강된다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();

		Link link = awaitLink(linkId, found -> found.getEnrichStatus() != EnrichStatus.PENDING);
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getSummary()).isEqualTo("첫째 줄\n둘째 줄\n셋째 줄");
	}

	@Test
	void 링크_저장이_롤백되면_보강하지_않는다() {
		transactionTemplate.executeWithoutResult(status -> {
			linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null));
			status.setRollbackOnly();
		});

		verify(linkEnrichListener, never()).onEnrichRequested(any());
		assertThat(linkRepository.count()).isZero();
	}

	@Test
	void 보강이_실패해도_저장한_링크는_남는다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.UNKNOWN_HOST));

		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, "제목", "메모", null)).linkId();

		Link link = awaitLink(linkId, found -> found.getEnrichStatus() != EnrichStatus.PENDING);
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.FAILED);
		assertThat(link.getTitle()).isEqualTo("제목");
		assertThat(link.getMemo()).isEqualTo("메모");
	}

	@Test
	void 추천_서랍이_지금_서랍과_같으면_추천하지_않는다() {
		Long linkId = saveLink(devCollection, null);

		linkEnrichService.enrich(linkId, me.getId());

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getSuggestedCollectionName()).isNull();
	}

	@Test
	void 보강하는_사이_URL이_바뀌면_옛_URL의_결과는_버린다() {
		Long linkId = saveLink(null);
		when(pageFetcher.fetch(URL)).thenAnswer(invocation -> {
			transactionTemplate.executeWithoutResult(status -> linkRepository.findById(linkId).orElseThrow()
				.changeUrl(NEW_URL, UrlNormalizer.hash(NEW_URL)));
			return PageFetchResult.success("Spring Blog", "본문 내용");
		});

		linkEnrichService.enrich(linkId, me.getId());

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.PENDING);
		assertThat(link.getSummary()).isNull();
	}

	@Test
	void 사용자가_수정하는_사이_보강이_끝나도_보강_결과가_남는다() {
		Long linkId = saveLink(null);
		TransactionTemplate enrichTransaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
		enrichTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		// 사용자 요청이 링크를 읽은 뒤, 저장하기 전에 보강 결과가 먼저 저장되는 상황
		transactionTemplate.executeWithoutResult(status -> {
			Link link = linkRepository.findById(linkId).orElseThrow();
			enrichTransaction.executeWithoutResult(inner -> linkEnrichService.enrich(linkId, me.getId()));
			link.changeMemo("메모");
		});

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getMemo()).isEqualTo("메모");
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getSummary()).isEqualTo("첫째 줄\n둘째 줄\n셋째 줄");
	}

	@Test
	void URL을_바꾸면_커밋_뒤_새_URL로_다시_보강한다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();
		awaitLink(linkId, found -> found.getEnrichStatus() == EnrichStatus.DONE);
		when(pageFetcher.fetch(NEW_URL)).thenReturn(PageFetchResult.success("Kotlin Docs", "새 본문"));

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(NEW_URL, null, null));

		verify(pageFetcher, timeout(ASYNC_WAIT_MILLIS)).fetch(NEW_URL);
		Link link = awaitLink(linkId, found -> found.getEnrichStatus() == EnrichStatus.DONE);
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getSummary()).isEqualTo("첫째 줄\n둘째 줄\n셋째 줄");
	}

	@Test
	void URL이_그대로면_다시_보강하지_않는다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();

		linkService.update(me.getId(), linkId, new LinkUpdateRequest("HTTPS://Spring.io/blog", "새 제목", null));

		verify(linkEnrichListener, times(1)).onEnrichRequested(any());
		awaitLink(linkId, found -> found.getEnrichStatus() != EnrichStatus.PENDING);
	}

	private Long saveLink(String title) {
		return saveLink(defaultCollection, title);
	}

	private Long saveLink(Collection collection, String title) {
		return linkRepository.save(Link.create(me, collection, URL, UrlNormalizer.hash(URL), title, null,
			LinkSource.MANUAL)).getId();
	}

	private void answer(String content) {
		when(llmClient.chat(anyList(), anyList())).thenReturn(new LlmResponse(content, List.of(), new LlmUsage(10, 20)));
	}

	private void assertFailed(Long linkId, String reason) {
		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.FAILED);
		assertThat(link.getEnrichError()).isEqualTo(reason);
		assertThat(link.getSummary()).isNull();
	}

	/** 비동기 보강이 끝날 때까지 기다린다. */
	private Link awaitLink(Long linkId, Predicate<Link> done) {
		long deadline = System.currentTimeMillis() + ASYNC_WAIT_MILLIS;
		Link link = linkRepository.findById(linkId).orElseThrow();
		while (!done.test(link) && System.currentTimeMillis() < deadline) {
			try {
				Thread.sleep(50);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				break;
			}
			link = linkRepository.findById(linkId).orElseThrow();
		}
		return link;
	}
}

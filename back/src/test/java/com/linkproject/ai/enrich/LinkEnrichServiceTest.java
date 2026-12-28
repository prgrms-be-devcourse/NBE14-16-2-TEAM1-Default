package com.linkproject.ai.enrich;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.ai.fetch.PageFetchFailure;
import com.linkproject.ai.fetch.PageFetchResult;
import com.linkproject.ai.fetch.PageFetcher;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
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
 * 자동 보강: 성공·페이지 실패 흐름, 실패해도 링크는 남는다, 사용자가 넣은 제목은 덮어쓰지 않는다,
 * URL을 바꾸면 다시 보강하고 옛 URL의 결과는 버린다.
 * 페이지는 가짜로 바꾼다. 보강은 커밋된 데이터로 동작하므로 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class LinkEnrichServiceTest {

	private static final String URL = "https://spring.io/blog";
	private static final String NEW_URL = "https://kotlinlang.org/docs";
	/** 비동기 보강을 기다리는 최대 시간. CI가 느려도 넉넉하게 잡는다. */
	private static final long ASYNC_WAIT_MILLIS = 10_000;

	@MockitoBean
	private PageFetcher pageFetcher;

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
	private TransactionTemplate transactionTemplate;

	private Member me;
	private Collection defaultCollection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		defaultCollection = collectionRepository.save(Collection.createDefault(me));
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", "본문 내용"));
	}

	@AfterEach
	void tearDown() {
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 비워_둔_제목은_페이지_제목으로_채워지고_DONE이다() {
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
	}

	@Test
	void 사용자가_넣은_제목은_덮어쓰지_않는다() {
		Long linkId = saveLink("내가 붙인 제목");

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("내가 붙인 제목");
	}

	@Test
	void 페이지_제목이_없으면_URL_제목을_그대로_두고_DONE이다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("", "본문 내용"));
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo(URL);
	}

	@Test
	void 페이지를_못_가져오면_FAILED이고_제목은_URL_그대로다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.TIMEOUT));
		Long linkId = saveLink(null);

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.FAILED);
		assertThat(link.getTitle()).isEqualTo(URL);
	}

	@Test
	void 실패한_뒤_다시_성공하면_DONE이다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.HTTP_ERROR));
		Long linkId = saveLink(null);
		linkEnrichService.enrich(linkId);
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", "본문 내용"));

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
	}

	@Test
	void 삭제된_링크는_아무것도_하지_않는다() {
		linkEnrichService.enrich(Long.MAX_VALUE);

		verify(pageFetcher, never()).fetch(anyString());
	}

	@Test
	void 링크를_저장하면_커밋_뒤_비동기로_보강된다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();

		Link link = awaitLink(linkId, found -> found.getEnrichStatus() != EnrichStatus.PENDING);
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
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
	void 보강하는_사이_URL이_바뀌면_옛_URL의_결과는_버린다() {
		Long linkId = saveLink(null);
		when(pageFetcher.fetch(URL)).thenAnswer(invocation -> {
			transactionTemplate.executeWithoutResult(status -> linkRepository.findById(linkId).orElseThrow()
				.changeUrl(NEW_URL, UrlNormalizer.hash(NEW_URL)));
			return PageFetchResult.success("Spring Blog", "본문 내용");
		});

		linkEnrichService.enrich(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.PENDING);
		assertThat(link.getTitle()).as("옛 페이지 제목을 쓰지 않는다").isEqualTo(NEW_URL);
	}

	@Test
	void 사용자가_수정하는_사이_보강이_끝나도_보강_결과가_남는다() {
		Long linkId = saveLink(null);
		TransactionTemplate enrichTransaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
		enrichTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		// 사용자 요청이 링크를 읽은 뒤, 저장하기 전에 보강 결과가 먼저 저장되는 상황
		transactionTemplate.executeWithoutResult(status -> {
			Link link = linkRepository.findById(linkId).orElseThrow();
			enrichTransaction.executeWithoutResult(inner -> linkEnrichService.enrich(linkId));
			link.changeMemo("메모");
		});

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getMemo()).isEqualTo("메모");
		assertThat(link.getEnrichStatus()).isEqualTo(EnrichStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
	}

	@Test
	void URL을_바꾸면_커밋_뒤_새_URL로_다시_보강한다() {
		when(pageFetcher.fetch(URL)).thenReturn(PageFetchResult.success("", "본문 내용"));
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();
		awaitLink(linkId, found -> found.getEnrichStatus() == EnrichStatus.DONE);
		when(pageFetcher.fetch(NEW_URL)).thenReturn(PageFetchResult.success("Kotlin Docs", "새 본문"));

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(NEW_URL, null, null));

		verify(pageFetcher, timeout(ASYNC_WAIT_MILLIS)).fetch(NEW_URL);
		Link link = awaitLink(linkId, found -> found.getEnrichStatus() == EnrichStatus.DONE);
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getTitle()).isEqualTo("Kotlin Docs");
	}

	@Test
	void URL이_그대로면_다시_보강하지_않는다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null)).linkId();

		linkService.update(me.getId(), linkId, new LinkUpdateRequest("HTTPS://Spring.io/blog", "새 제목", null));

		verify(linkEnrichListener, times(1)).onEnrichRequested(any());
		awaitLink(linkId, found -> found.getEnrichStatus() != EnrichStatus.PENDING);
	}

	private Long saveLink(String title) {
		return linkRepository.save(Link.create(me, defaultCollection, URL, UrlNormalizer.hash(URL), title, null,
			LinkSource.MANUAL)).getId();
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

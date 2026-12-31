package com.linkproject.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.linkproject.ai.enrich.LinkEnrichService;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.exception.TagErrorCode;
import com.linkproject.tag.repository.LinkTagRepository;
import com.linkproject.tag.repository.TagRepository;

/**
 * 이슈 #108: 태그 오류가 나면 링크도 저장되지 않고, 태그 연결이 태그 삭제나 다른 연결과 겹쳐도 서버 오류가 나지 않는다.
 * 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다. 원문을 가져오지 않게 자동 보강은 막는다.
 */
@SpringBootTest
class LinkTagConcurrencyTest {

	private static final int ROUNDS = 10;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TagService tagService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private LinkTagRepository linkTagRepository;

	@MockitoBean
	private LinkEnrichService linkEnrichService;

	private Member me;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		collectionRepository.save(Collection.createDefault(me));
	}

	@AfterEach
	void tearDown() {
		linkTagRepository.deleteAllInBatch();
		linkRepository.deleteAllInBatch();
		tagRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 없는_태그가_있으면_링크도_저장되지_않는다() {
		assertThatThrownBy(() -> createLink(List.of(createTag("Spring"), 999_999L)))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.TAG_NOT_FOUND));

		assertThat(linkRepository.count()).isZero();
		assertThat(linkTagRepository.count()).isZero();
	}

	@Test
	void 수정에_없는_태그가_있으면_서랍과_메모도_바뀌지_않는다() {
		Long linkId = createLink(null);
		Long before = linkService.getLink(me.getId(), linkId).collectionId();
		Long other = collectionRepository.save(Collection.create(me, "개발")).getId();

		assertThatThrownBy(() -> linkService.update(me.getId(), linkId,
			new LinkUpdateRequest(null, null, "새 메모", other, List.of(999_999L), null)))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.TAG_NOT_FOUND));

		assertThat(linkService.getLink(me.getId(), linkId).collectionId()).isEqualTo(before);
		assertThat(linkService.getLink(me.getId(), linkId).memo()).isNull();
	}

	@Test
	void 같은_링크에_같은_태그를_동시에_붙여도_모두_성공한다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			Long tagId = createTag("태그 " + round);
			Long linkId = createLink(null);
			Callable<Boolean> attach = () -> succeeds(() -> attach(linkId, tagId));

			assertThat(runTogether(attach, attach, attach)).containsOnly(true);
			assertThat(linkService.getLink(me.getId(), linkId).tags()).hasSize(1);
		}
	}

	@Test
	void 태그를_붙이는_사이_그_태그를_지워도_404이거나_함께_떼어진다() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			Long tagId = createTag("태그 " + round);
			Long linkId = createLink(null);

			List<Boolean> results = runTogether(
				() -> succeeds(() -> attach(linkId, tagId)),
				() -> succeeds(() -> createLink(List.of(tagId))),
				() -> succeeds(() -> tagService.delete(me.getId(), tagId)));

			assertThat(results.getLast()).isTrue();
			assertThat(tagRepository.count()).isZero();
			assertThat(linkTagRepository.count()).isZero();
		}
	}

	/** 성공하면 true, 40480이면 false. 다른 예외는 그대로 던져 테스트가 실패한다. */
	private static boolean succeeds(Runnable action) {
		try {
			action.run();
			return true;
		} catch (BusinessException exception) {
			assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.TAG_NOT_FOUND);
			return false;
		}
	}

	@SafeVarargs
	private static List<Boolean> runTogether(Callable<Boolean>... actions) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(actions.length)) {
			List<Boolean> results = new ArrayList<>();
			for (Future<Boolean> result : executor.invokeAll(List.of(actions))) {
				results.add(result.get());
			}
			return results;
		}
	}

	private Long createTag(String name) {
		return tagService.create(me.getId(), new TagCreateRequest(name, null)).tagId();
	}

	private Long createLink(List<Long> tagIds) {
		return linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, tagIds)).linkId();
	}

	private void attach(Long linkId, Long tagId) {
		linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, null, null, null, List.of(tagId), null));
	}
}

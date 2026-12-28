package com.linkproject.tag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.linkproject.global.entity.Color;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.dto.TagUpdateRequest;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.exception.TagErrorCode;
import com.linkproject.tag.repository.TagRepository;

/**
 * 이슈 #106·#107: 회원당 50개까지, 51번째는 40981. 동시에 만들거나 바꿔도 개수를 넘거나 같은 이름이 생기지 않는다.
 * 여러 스레드가 커밋된 데이터를 봐야 해서 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class TagLimitTest {

	private static final int REQUESTS = 4;

	@Autowired
	private TagService tagService;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member me;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
	}

	@AfterEach
	void tearDown() {
		tagRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 태그는_50개까지_만들고_51번째는_40981이다() {
		fillUpTo(Tag.MAX_PER_MEMBER - 1);

		create(me, "50번째");

		assertThat(tagRepository.countByMemberId(me.getId())).isEqualTo(50);
		assertThatThrownBy(() -> create(me, "51번째"))
			.isInstanceOfSatisfying(BusinessException.class, exception -> {
				assertThat(exception.getErrorCode()).isEqualTo(TagErrorCode.TAG_LIMIT_EXCEEDED);
				assertThat(exception.getErrorCode().getCode()).isEqualTo(40981);
			});
	}

	@Test
	void 다른_회원의_태그는_세지_않는다() {
		fillUpTo(Tag.MAX_PER_MEMBER);
		Member other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "다른"));

		create(other, "Spring");

		assertThat(tagRepository.countByMemberId(other.getId())).isEqualTo(1);
	}

	@Test
	void 한_자리_남았을_때_동시에_만들면_하나만_성공한다() throws Exception {
		fillUpTo(Tag.MAX_PER_MEMBER - 1);

		assertThat(createConcurrently(number -> "동시 " + number, TagErrorCode.TAG_LIMIT_EXCEEDED)).isEqualTo(1);
		assertThat(tagRepository.countByMemberId(me.getId())).isEqualTo(50);
	}

	@Test
	void 같은_이름을_동시에_만들면_하나만_성공한다() throws Exception {
		assertThat(createConcurrently(number -> "Spring", TagErrorCode.DUPLICATE_TAG_NAME)).isEqualTo(1);
		assertThat(tagRepository.countByMemberId(me.getId())).isEqualTo(1);
	}

	@Test
	void 여러_태그를_동시에_같은_이름으로_바꾸면_하나만_성공한다() throws Exception {
		fillUpTo(REQUESTS);
		List<Long> tagIds = tagRepository.findAll().stream().map(Tag::getId).toList();

		assertThat(runConcurrently(number -> tagService.update(me.getId(), tagIds.get(number),
			new TagUpdateRequest("Spring", null)), TagErrorCode.DUPLICATE_TAG_NAME)).isEqualTo(1);
		assertThat(tagRepository.findAll()).extracting(Tag::getNameKey).containsOnlyOnce("spring");
	}

	@Test
	void 같은_태그를_동시에_삭제하면_하나만_성공하고_나머지는_40480이다() throws Exception {
		fillUpTo(1);
		Long tagId = tagRepository.findAll().getFirst().getId();

		assertThat(runConcurrently(number -> tagService.delete(me.getId(), tagId), TagErrorCode.TAG_NOT_FOUND))
			.isEqualTo(1);
		assertThat(tagRepository.count()).isZero();
	}

	private int createConcurrently(IntFunction<String> name, ErrorCode expected) throws Exception {
		return runConcurrently(number -> create(me, name.apply(number)), expected);
	}

	/** 동시에 실행해 성공한 수를 돌려준다. expected가 아닌 예외가 나면 테스트가 실패한다. */
	private int runConcurrently(IntConsumer action, ErrorCode expected) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Boolean>> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(REQUESTS)) {
			for (int i = 0; i < REQUESTS; i++) {
				int number = i;
				results.add(executor.submit(() -> {
					start.await();
					try {
						action.accept(number);
						return true;
					} catch (BusinessException exception) {
						assertThat(exception.getErrorCode()).isEqualTo(expected);
						return false;
					}
				}));
			}
			start.countDown();
		}
		int succeeded = 0;
		for (Future<Boolean> result : results) {
			succeeded += result.get() ? 1 : 0;
		}
		return succeeded;
	}

	private void create(Member member, String name) {
		tagService.create(member.getId(), new TagCreateRequest(name, null));
	}

	private void fillUpTo(int total) {
		tagRepository.saveAll(IntStream.range(0, total)
			.mapToObj(number -> Tag.create(me, "태그 " + number, Color.GRAY))
			.toList());
	}
}

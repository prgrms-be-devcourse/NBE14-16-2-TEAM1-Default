package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.entity.PreviewStatus;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/** 이슈 #15 완료 조건: 링크 추가(LINK-01)의 서랍 선택·URL 검사. 테스트마다 롤백한다. */
@SpringBootTest
@Transactional
class LinkServiceTest {

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	private Member me;
	private Collection defaultCollection;
	private Collection devCollection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		defaultCollection = collectionRepository.save(Collection.createDefault(me));
		devCollection = collectionRepository.save(Collection.create(me, "개발 공부"));
	}

	@Test
	void 서랍을_고르지_않으면_미분류_서랍에_저장된다() {
		LinkSummary response = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "Spring Blog", "메모", null, null));

		assertThat(response.linkId()).isNotNull();
		assertThat(response.collectionId()).isEqualTo(defaultCollection.getId());
		assertThat(response.collectionName()).isEqualTo(Collection.DEFAULT_NAME);
		assertThat(response.title()).isEqualTo("Spring Blog");
		assertThat(response.memo()).isEqualTo("메모");
		assertThat(response.read()).isFalse();
		assertThat(response.favorite()).isFalse();
		assertThat(response.previewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(response.createdAt()).isNotNull();
	}

	@Test
	void 고른_서랍에_저장된다() {
		LinkSummary response = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, devCollection.getId(), null));

		assertThat(response.collectionId()).isEqualTo(devCollection.getId());
		assertThat(response.collectionName()).isEqualTo("개발 공부");
	}

	@Test
	void 제목을_비우면_URL이_제목이_된다() {
		LinkSummary response = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", "", null, null, null));

		assertThat(response.title()).isEqualTo("https://spring.io/blog");
	}

	@Test
	void 같은_서랍에_같은_URL을_여러_번_저장할_수_있다() {
		LinkCreateRequest request = new LinkCreateRequest("https://spring.io/blog", null, null, null, null);

		Long first = linkService.create(me.getId(), request).linkId();
		Long second = linkService.create(me.getId(), request).linkId();

		assertThat(second).isNotEqualTo(first);
	}

	@Test
	void 다른_서랍이면_같은_URL도_저장할_수_있다() {
		linkService.create(me.getId(), new LinkCreateRequest("https://spring.io/blog", null, null, null, null));

		LinkSummary response = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, devCollection.getId(), null));

		assertThat(response.collectionId()).isEqualTo(devCollection.getId());
	}

	@Test
	void 다른_회원의_서랍에는_저장할_수_없다() {
		Member other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));
		Collection othersCollection = collectionRepository.save(Collection.createDefault(other));

		assertErrorCode(() -> linkService.create(me.getId(),
				new LinkCreateRequest("https://spring.io/blog", null, null, othersCollection.getId(), null)),
			CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void http_https가_아니면_잘못된_URL이다() {
		assertErrorCode(() -> linkService.create(me.getId(),
			new LinkCreateRequest("ftp://spring.io/file", null, null, null, null)), LinkErrorCode.INVALID_URL);
	}

	@Test
	void 호스트가_없으면_잘못된_URL이다() {
		assertErrorCode(() -> linkService.create(me.getId(),
			new LinkCreateRequest("https:///a", null, null, null, null)), LinkErrorCode.INVALID_URL);
	}

	@Test
	void 호스트가_잘못되면_잘못된_URL이다() {
		assertErrorCode(() -> linkService.create(me.getId(),
			new LinkCreateRequest("https://a..b.com/x", null, null, null, null)), LinkErrorCode.INVALID_URL);
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}

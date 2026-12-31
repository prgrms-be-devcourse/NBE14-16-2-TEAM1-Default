package com.linkproject.link.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.PreviewStatus;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

/** 이슈 #18 완료 조건: 보낸 값만 수정, 빈 제목·빈 메모, 남의 링크 404, 보강 초기화. */
@SpringBootTest
@Transactional
class LinkUpdateServiceTest {

	@Autowired
	private LinkService linkService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Collection collection;
	private Long linkId;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "민지"));
		collection = collectionRepository.save(Collection.create(me, "개발 공부"));
		linkId = save("https://spring.io/blog", "Spring Blog", "메모");
	}

	@Test
	void 보낸_값만_바뀌고_나머지는_그대로다() {
		LinkDetailResponse response = update(null, "새 제목", null);

		assertThat(response.title()).isEqualTo("새 제목");
		assertThat(response.url()).isEqualTo("https://spring.io/blog");
		assertThat(response.memo()).isEqualTo("메모");
	}

	@Test
	void 제목을_빈_값으로_보내면_URL이_제목이_된다() {
		assertThat(update(null, " ", null).title()).isEqualTo("https://spring.io/blog");
	}

	@Test
	void 메모를_빈_값으로_보내면_메모가_지워진다() {
		assertThat(update(null, null, "").memo()).isNull();
	}

	@Test
	void URL과_빈_제목을_함께_보내면_새_URL이_제목이_된다() {
		assertThat(update("https://kotlinlang.org", "", null).title()).isEqualTo("https://kotlinlang.org");
	}

	@Test
	void URL이_바뀌면_보강을_처음부터_다시_한다() {
		execute("update link set preview_status = 'FAILED' where id = :id");

		LinkDetailResponse response = update("https://kotlinlang.org", null, null);

		assertThat(response.url()).isEqualTo("https://kotlinlang.org");
		assertThat(response.title()).isEqualTo("Spring Blog");
		assertThat(response.previewStatus()).isEqualTo(PreviewStatus.PENDING);
	}

	@Test
	void URL로_채워진_제목은_URL을_바꾸면_새_URL로_바뀐다() {
		linkId = save("https://spring.io/guides", null, null);

		assertThat(update("https://kotlinlang.org", null, null).title()).isEqualTo("https://kotlinlang.org");
	}

	@Test
	void 페이지_제목으로_채워진_제목도_URL을_바꾸면_새_URL로_바뀐다() {
		linkId = save("https://spring.io/guides", null, null);
		entityManager.find(Link.class, linkId).completeEnrichment("Spring Guides");

		assertThat(update("https://kotlinlang.org", null, null).title()).isEqualTo("https://kotlinlang.org");
	}

	@Test
	void 지금_제목과_새_URL을_함께_보내도_자동_제목이_유지된다() {
		linkId = save("https://spring.io/guides", null, null);
		entityManager.find(Link.class, linkId).completeEnrichment("Spring Guides");

		assertThat(update("https://kotlinlang.org", "Spring Guides", null).title()).isEqualTo("https://kotlinlang.org");
		assertThat(update("https://docs.oracle.com", null, null).title()).isEqualTo("https://docs.oracle.com");
	}

	@Test
	void 페이지_제목을_가져와도_수정_시각은_그대로다() {
		linkId = save("https://spring.io/guides", null, null);
		LocalDateTime before = linkService.getLink(me.getId(), linkId).updatedAt();

		entityManager.find(Link.class, linkId).completeEnrichment("Spring Guides");
		entityManager.flush();

		LinkDetailResponse response = linkService.getLink(me.getId(), linkId);
		assertThat(response.title()).isEqualTo("Spring Guides");
		assertThat(response.updatedAt()).isEqualTo(before);
	}

	@Test
	void 수정_응답의_수정_시각은_수정한_뒤의_시각이다() {
		LocalDateTime before = LocalDateTime.of(2020, 1, 1, 0, 0);
		execute("update link set updated_at = '2020-01-01 00:00:00' where id = :id");

		assertThat(update(null, "새 제목", null).updatedAt()).isAfter(before);
	}

	@Test
	void 같은_서랍에_있는_URL로도_바꿀_수_있다() {
		save("https://kotlinlang.org", null, null);

		assertThat(update("https://kotlinlang.org", null, null).url()).isEqualTo("https://kotlinlang.org");
	}

	@Test
	void 지금과_같은_URL을_보내면_보강을_다시_하지_않는다() {
		execute("update link set preview_status = 'DONE' where id = :id");

		LinkDetailResponse response = update("https://spring.io/blog", null, null);

		assertThat(response.url()).isEqualTo("https://spring.io/blog");
		assertThat(response.previewStatus()).isEqualTo(PreviewStatus.DONE);
	}

	@Test
	void 잘못된_URL로_바꾸면_잘못된_URL이다() {
		assertErrorCode(() -> update("ftp://spring.io", null, null), LinkErrorCode.INVALID_URL);
	}

	@Test
	void 즐겨찾기를_지정하고_해제해도_나머지와_수정_시각은_그대로다() {
		entityManager.flush();
		entityManager.clear();
		LinkDetailResponse before = linkService.getLink(me.getId(), linkId);

		LinkDetailResponse on = updateFavorite(true);
		assertThat(on.favorite()).isTrue();
		assertThat(on.title()).isEqualTo(before.title());
		assertThat(on.memo()).isEqualTo(before.memo());
		assertThat(on.updatedAt()).isEqualTo(before.updatedAt());

		LinkDetailResponse off = updateFavorite(false);
		assertThat(off.favorite()).isFalse();
		assertThat(off.updatedAt()).isEqualTo(before.updatedAt());
	}

	@Test
	void 이미_같은_즐겨찾기_상태여도_성공한다() {
		assertThat(updateFavorite(false).favorite()).isFalse();
		updateFavorite(true);
		assertThat(updateFavorite(true).favorite()).isTrue();
	}

	@Test
	void 즐겨찾기를_보내지_않으면_그대로다() {
		updateFavorite(true);

		assertThat(update(null, "새 제목", null).favorite()).isTrue();
	}

	@Test
	void 남의_링크면_링크를_찾을_수_없다() {
		Member stranger = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "남"));

		assertErrorCode(() -> linkService.update(stranger.getId(), linkId, new LinkUpdateRequest(null, "제목", null, null, null, null)),
			LinkErrorCode.LINK_NOT_FOUND);
	}

	private Long save(String url, String title, String memo) {
		return linkService.create(me.getId(), new LinkCreateRequest(url, title, memo, collection.getId(), null)).linkId();
	}

	private LinkDetailResponse updateFavorite(boolean favorite) {
		linkService.update(me.getId(), linkId, new LinkUpdateRequest(null, null, null, null, null, favorite));
		entityManager.flush();
		entityManager.clear();
		return linkService.getLink(me.getId(), linkId);
	}

	private LinkDetailResponse update(String url, String title, String memo) {
		LinkDetailResponse response = linkService.update(me.getId(), linkId, new LinkUpdateRequest(url, title, memo, null, null, null));
		entityManager.flush();
		return response;
	}

	/** 아직 기능이 없는 보강 상태를 SQL로 넣고, 다음 조회가 DB에서 다시 읽도록 비운다. */
	private void execute(String sql) {
		entityManager.flush();
		entityManager.createNativeQuery(sql).setParameter("id", linkId).executeUpdate();
		entityManager.clear();
	}

	private void assertErrorCode(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}

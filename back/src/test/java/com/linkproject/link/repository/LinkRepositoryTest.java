package com.linkproject.link.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.support.RepositoryTest;
import com.linkproject.link.entity.PreviewStatus;
import com.linkproject.link.entity.Link;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

@RepositoryTest
class LinkRepositoryTest {

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private EntityManager entityManager;

	private Member member;
	private Collection collection;
	private Collection otherCollection;

	@BeforeEach
	void setUp() {
		member = memberRepository.save(Member.create("link@test.com", "{bcrypt}hashed", "링크테스터"));
		collection = collectionRepository.save(Collection.createDefault(member));
		otherCollection = collectionRepository.save(Collection.create(member, "개발 공부"));
	}

	@Test
	void 새_링크는_미리보기_대기_안_읽음_즐겨찾기_아님으로_저장되고_생성_수정_시각이_채워진다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getMemberId()).isEqualTo(member.getId());
		assertThat(saved.getCollectionId()).isEqualTo(collection.getId());
		assertThat(saved.getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(saved.isRead()).isFalse();
		assertThat(saved.isFavorite()).isFalse();
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getUpdatedAt()).isNotNull();
	}

	@Test
	void enum은_DB에_이름_문자열로_저장된다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));

		Object status = entityManager
			.createNativeQuery("select preview_status from link where id = :id")
			.setParameter("id", saved.getId())
			.getSingleResult();

		assertThat(status).isEqualTo("PENDING");
	}

	@Test
	void 제목이_비어_있으면_URL로_채운다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "  "));

		assertThat(saved.getTitle()).isEqualTo("https://spring.io/blog");
		assertThat(saved.isAutoTitle()).isTrue();
	}

	@Test
	void 제목을_URL로_채울_때_100자를_넘으면_자른다() {
		String longUrl = "https://spring.io/" + "a".repeat(200);

		Link saved = linkRepository.saveAndFlush(link(collection, longUrl, null));

		assertThat(saved.getTitle()).hasSize(Link.TITLE_MAX_LENGTH);
	}

	@Test
	void 같은_서랍에_같은_URL을_여러_번_저장할_수_있다() {
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "첫 번째"));
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "두 번째"));

		assertThat(linkRepository.count()).isEqualTo(2);
	}

	@Test
	void 다른_서랍이면_같은_URL도_저장할_수_있다() {
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "서랍 A"));
		linkRepository.saveAndFlush(link(otherCollection, "https://spring.io/blog", "서랍 B"));

		assertThat(linkRepository.count()).isEqualTo(2);
	}

	@Test
	void 없는_회원의_링크는_외래_키_제약으로_저장할_수_없다() {
		assertThatThrownBy(() -> insertLinkRow(999_999L, collection.getId()))
			.isInstanceOf(PersistenceException.class);
	}

	@Test
	void 없는_서랍의_링크는_외래_키_제약으로_저장할_수_없다() {
		assertThatThrownBy(() -> insertLinkRow(member.getId(), 999_999L))
			.isInstanceOf(PersistenceException.class);
	}

	@Test
	void 다른_회원의_서랍에는_링크를_만들_수_없다() {
		Member other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hashed", "다른회원"));
		Collection othersCollection = collectionRepository.save(Collection.createDefault(other));

		assertThatThrownBy(() -> link(othersCollection, "https://spring.io/blog", "남의 서랍"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void URL은_앞뒤_공백을_지우고_저장한다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "  https://spring.io/blog  ", null));

		assertThat(saved.getUrl()).isEqualTo("https://spring.io/blog");
		assertThat(saved.getTitle()).isEqualTo("https://spring.io/blog");
	}

	/** Link.create는 회원·서랍이 맞는지 먼저 검사하므로, DB의 외래 키 제약은 SQL로 직접 넣어 확인한다. */
	private void insertLinkRow(Long memberId, Long collectionId) {
		entityManager.createNativeQuery("""
				insert into link (member_id, collection_id, url, title, auto_title, preview_status,
					unread_since, unread_notify_count, is_favorite, created_at, updated_at)
				values (:memberId, :collectionId, 'https://spring.io/blog', 'Spring Blog', false, 'PENDING',
					current_date, 0, false, :now, :now)
				""")
			.setParameter("memberId", memberId)
			.setParameter("collectionId", collectionId)
			.setParameter("now", LocalDateTime.now())
			.executeUpdate();
	}

	@Test
	void 내_링크는_ID와_회원으로_조회된다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));

		assertThat(linkRepository.findByIdAndMemberId(saved.getId(), member.getId())).contains(saved);
	}

	@Test
	void 다른_회원의_링크는_조회되지_않는다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));
		Member other = memberRepository.save(Member.create("other2@test.com", "{bcrypt}hashed", "남"));

		assertThat(linkRepository.findByIdAndMemberId(saved.getId(), other.getId())).isEmpty();
	}

	private Link link(Collection target, String url, String title) {
		return Link.create(member, target, url, title, null);
	}
}

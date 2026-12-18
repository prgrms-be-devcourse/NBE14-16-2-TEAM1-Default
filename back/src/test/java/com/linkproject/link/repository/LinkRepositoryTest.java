package com.linkproject.link.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.config.JpaAuditingConfig;
import com.linkproject.link.entity.EnrichStatus;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.LinkSource;
import com.linkproject.link.util.UrlNormalizer;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

@DataJpaTest
@Import(JpaAuditingConfig.class)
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
	void 새_링크는_보강_대기_안_읽음_즐겨찾기_아님으로_저장되고_생성_수정_시각이_채워진다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getMemberId()).isEqualTo(member.getId());
		assertThat(saved.getCollectionId()).isEqualTo(collection.getId());
		assertThat(saved.getEnrichStatus()).isEqualTo(EnrichStatus.PENDING);
		assertThat(saved.getSource()).isEqualTo(LinkSource.MANUAL);
		assertThat(saved.isRead()).isFalse();
		assertThat(saved.isFavorite()).isFalse();
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getUpdatedAt()).isNotNull();
	}

	@Test
	void enum은_DB에_이름_문자열로_저장된다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));

		Object[] row = (Object[])entityManager
			.createNativeQuery("select enrich_status, source from link where id = :id")
			.setParameter("id", saved.getId())
			.getSingleResult();

		assertThat(row[0]).isEqualTo("PENDING");
		assertThat(row[1]).isEqualTo("MANUAL");
	}

	@Test
	void 제목이_비어_있으면_URL로_채운다() {
		Link saved = linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "  "));

		assertThat(saved.getTitle()).isEqualTo("https://spring.io/blog");
	}

	@Test
	void 제목을_URL로_채울_때_100자를_넘으면_자른다() {
		String longUrl = "https://spring.io/" + "a".repeat(200);

		Link saved = linkRepository.saveAndFlush(link(collection, longUrl, null));

		assertThat(saved.getTitle()).hasSize(Link.TITLE_MAX_LENGTH);
	}

	@Test
	void 같은_서랍에_표기만_다른_같은_URL은_저장할_수_없다() {
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "첫 번째"));

		assertThatThrownBy(() -> linkRepository.saveAndFlush(link(collection, "HTTPS://Spring.io/blog/", "두 번째")))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 다른_서랍이면_같은_URL도_저장할_수_있다() {
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "서랍 A"));
		linkRepository.saveAndFlush(link(otherCollection, "https://spring.io/blog", "서랍 B"));

		assertThat(linkRepository.count()).isEqualTo(2);
	}

	@Test
	void 같은_서랍에_같은_URL이_있는지_확인할_수_있다() {
		linkRepository.saveAndFlush(link(collection, "https://spring.io/blog", "Spring Blog"));
		String hash = UrlNormalizer.hash("https://Spring.io/blog/");

		assertThat(linkRepository.existsByCollectionIdAndUrlHash(collection.getId(), hash)).isTrue();
		assertThat(linkRepository.existsByCollectionIdAndUrlHash(otherCollection.getId(), hash)).isFalse();
	}

	@Test
	void 없는_회원의_링크는_외래_키_제약으로_저장할_수_없다() {
		Member notSaved = memberRepository.getReferenceById(999_999L);
		Link orphan = Link.create(notSaved, collection, "https://spring.io/blog",
			UrlNormalizer.hash("https://spring.io/blog"), null, null, LinkSource.MANUAL);

		assertThatThrownBy(() -> linkRepository.saveAndFlush(orphan))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 없는_서랍의_링크는_외래_키_제약으로_저장할_수_없다() {
		Collection notSaved = collectionRepository.getReferenceById(999_999L);
		Link orphan = Link.create(member, notSaved, "https://spring.io/blog",
			UrlNormalizer.hash("https://spring.io/blog"), null, null, LinkSource.MANUAL);

		assertThatThrownBy(() -> linkRepository.saveAndFlush(orphan))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	private Link link(Collection target, String url, String title) {
		return Link.create(member, target, url, UrlNormalizer.hash(url), title, null, LinkSource.MANUAL);
	}
}

package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #7 완료 조건: 회원 한 명당 기본 서랍이 하나만 생김, 다른 회원의 서랍은 조회되지 않음(404).
 * 롤백 여부를 실제 커밋으로 확인해야 해서 테스트 클래스에 @Transactional을 붙이지 않고 매번 비운다.
 */
@SpringBootTest
class CollectionServiceTest {

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	private Member me;
	private Member other;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "채운"));
	}

	@AfterEach
	void tearDown() {
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 기본_서랍은_미분류_이름과_기본_여부로_만들어진다() {
		Long collectionId = collectionService.createDefaultCollection(me.getId());

		Collection collection = collectionRepository.findById(collectionId).orElseThrow();
		assertThat(collection.getMemberId()).isEqualTo(me.getId());
		assertThat(collection.getName()).isEqualTo("미분류");
		assertThat(collection.isDefault()).isTrue();
		assertThat(collection.getCreatedAt()).isNotNull();
		assertThat(collection.getUpdatedAt()).isNotNull();
	}

	@Test
	void 두_번_호출해도_회원당_기본_서랍은_하나다() {
		Long firstId = collectionService.createDefaultCollection(me.getId());
		Long secondId = collectionService.createDefaultCollection(me.getId());

		assertThat(secondId).isEqualTo(firstId);
		assertThat(collectionRepository.count()).isEqualTo(1);
	}

	@Test
	void 다른_회원은_각자_같은_이름의_기본_서랍을_가진다() {
		Long mine = collectionService.createDefaultCollection(me.getId());
		Long others = collectionService.createDefaultCollection(other.getId());

		assertThat(mine).isNotEqualTo(others);
		assertThat(collectionService.getDefaultCollection(other.getId()).getName()).isEqualTo("미분류");
	}

	@Test
	void 같은_회원은_미분류와_같은_이름의_서랍을_만들_수_없다() {
		collectionService.createDefaultCollection(me.getId());

		assertThatThrownBy(() -> collectionRepository.saveAndFlush(Collection.create(me, "미분류")))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 서랍_이름은_앞뒤_공백을_제거하고_대소문자를_구분한다() {
		Collection saved = collectionRepository.saveAndFlush(Collection.create(me, "  Spring  "));
		collectionRepository.saveAndFlush(Collection.create(me, "spring"));

		assertThat(saved.getName()).isEqualTo("Spring");
		assertThat(saved.isDefault()).isFalse();
	}

	@Test
	void 없는_회원에게는_서랍을_만들_수_없다() {
		assertThatThrownBy(() -> collectionService.createDefaultCollection(999_999L))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(collectionRepository.count()).isZero();
	}

	@Test
	void 내_기본_서랍을_조회한다() {
		Long collectionId = collectionService.createDefaultCollection(me.getId());

		assertThat(collectionService.getDefaultCollection(me.getId()).getId()).isEqualTo(collectionId);
	}

	@Test
	void 내_서랍은_조회된다() {
		Long collectionId = collectionService.createDefaultCollection(me.getId());

		assertThat(collectionService.getMyCollection(me.getId(), collectionId).getId()).isEqualTo(collectionId);
	}

	@Test
	void 다른_회원의_서랍은_없는_서랍처럼_404다() {
		Long othersCollectionId = collectionService.createDefaultCollection(other.getId());

		assertThatThrownBy(() -> collectionService.getMyCollection(me.getId(), othersCollectionId))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException)exception).getErrorCode())
				.isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void 저장소_없음은_API_명세_확정값이다() {
		CollectionErrorCode errorCode = CollectionErrorCode.COLLECTION_NOT_FOUND;

		assertThat(errorCode.getCode()).isEqualTo(40420);
		assertThat(errorCode.getHttpStatus().value()).isEqualTo(404);
		assertThat(errorCode.getMessage()).isEqualTo("저장소를 찾을 수 없습니다.");
	}

	@Test
	void 없는_서랍도_404다() {
		assertThatThrownBy(() -> collectionService.getMyCollection(me.getId(), 999_999L))
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException)exception).getErrorCode())
				.isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
	}

	@Test
	void 회원_저장_후_가입이_실패하면_회원과_기본_서랍이_함께_롤백된다() {
		// 회원가입(#11)이 같은 트랜잭션에서 회원을 저장하고 기본 서랍을 만든 뒤 실패하는 상황
		assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
			Member member = memberRepository.save(Member.create("signup@test.com", "{bcrypt}hash", "가입자"));
			collectionService.createDefaultCollection(member.getId());
			throw new IllegalStateException("가입 중 실패");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(memberRepository.existsByEmail("signup@test.com")).isFalse();
		assertThat(collectionRepository.count()).isZero();
	}

	@Test
	void 기본_서랍이_없는_회원은_서버_오류로_처리한다() {
		assertThatThrownBy(() -> collectionService.getDefaultCollection(me.getId()))
				.isInstanceOf(IllegalStateException.class);
	}
}

package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.CollectionResponse;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #20 완료 조건: 생성·같은 이름 409(공백만 다른 경우 포함)·대소문자만 다르면 생성, 목록 정렬, 남의 서랍 제외.
 * 테스트마다 롤백한다.
 */
@SpringBootTest
@Transactional
class CollectionCreateListServiceTest {

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member me;
	private Member other;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		other = memberRepository.save(Member.create("other@test.com", "{bcrypt}hash", "다른"));
		collectionService.createDefaultCollection(me);
		collectionService.createDefaultCollection(other);
	}

	@Test
	void 서랍을_만들면_내_일반_서랍으로_저장된다() {
		CollectionResponse response = collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부"));

		assertThat(response.collectionId()).isNotNull();
		assertThat(response.name()).isEqualTo("개발 공부");
		assertThat(response.isDefault()).isFalse();
		Collection saved = collectionRepository.findById(response.collectionId()).orElseThrow();
		assertThat(saved.getMemberId()).isEqualTo(me.getId());
	}

	@Test
	void 이름의_앞뒤_공백은_지우고_저장한다() {
		CollectionResponse response = collectionService.create(me.getId(), new CollectionCreateRequest("  개발 공부  "));

		assertThat(response.name()).isEqualTo("개발 공부");
	}

	@Test
	void 내_서랍과_같은_이름이면_409다() {
		collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부"));

		assertDuplicate(() -> collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부")));
	}

	@Test
	void 공백만_다른_같은_이름도_409다() {
		collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부"));

		assertDuplicate(() -> collectionService.create(me.getId(), new CollectionCreateRequest(" 개발 공부 ")));
	}

	@Test
	void 미분류와_같은_이름도_409다() {
		assertDuplicate(() -> collectionService.create(me.getId(), new CollectionCreateRequest(Collection.DEFAULT_NAME)));
	}

	@Test
	void 대소문자만_다르면_만들_수_있다() {
		collectionService.create(me.getId(), new CollectionCreateRequest("Spring"));

		CollectionResponse response = collectionService.create(me.getId(), new CollectionCreateRequest("spring"));

		assertThat(response.name()).isEqualTo("spring");
	}

	@Test
	void 다른_회원의_서랍과_같은_이름은_만들_수_있다() {
		collectionService.create(other.getId(), new CollectionCreateRequest("개발 공부"));

		CollectionResponse response = collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부"));

		assertThat(response.name()).isEqualTo("개발 공부");
	}

	@Test
	void 목록은_미분류가_맨_위이고_나머지는_최근_생성순이다() {
		collectionService.create(me.getId(), new CollectionCreateRequest("첫째"));
		collectionService.create(me.getId(), new CollectionCreateRequest("둘째"));
		collectionService.create(me.getId(), new CollectionCreateRequest("셋째"));

		List<CollectionResponse> collections = collectionService.getMyCollections(me.getId());

		assertThat(collections).extracting(CollectionResponse::name)
				.containsExactly(Collection.DEFAULT_NAME, "셋째", "둘째", "첫째");
		assertThat(collections).extracting(CollectionResponse::isDefault)
				.containsExactly(true, false, false, false);
	}

	@Test
	void 목록에_다른_회원의_서랍은_나오지_않는다() {
		collectionService.create(other.getId(), new CollectionCreateRequest("남의 서랍"));

		List<CollectionResponse> collections = collectionService.getMyCollections(me.getId());

		assertThat(collections).extracting(CollectionResponse::name).containsExactly(Collection.DEFAULT_NAME);
	}

	@Test
	void 서랍_이름_중복은_저장소_담당이_정한_40920이다() {
		CollectionErrorCode errorCode = CollectionErrorCode.DUPLICATE_COLLECTION_NAME;

		assertThat(errorCode.getCode()).isEqualTo(40920);
		assertThat(errorCode.getHttpStatus().value()).isEqualTo(409);
	}

	private void assertDuplicate(Runnable action) {
		assertThatThrownBy(action::run)
				.isInstanceOf(BusinessException.class)
				.extracting(exception -> ((BusinessException)exception).getErrorCode())
				.isEqualTo(CollectionErrorCode.DUPLICATE_COLLECTION_NAME);
	}
}

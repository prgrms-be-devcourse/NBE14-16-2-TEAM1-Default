package com.linkproject.collection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #20: 미리 하는 이름 중복 확인을 지나친 요청(동시 요청)이 DB 유니크 제약에 걸리면 409로 바꾸고,
 * 다른 제약 위반은 409로 바꾸지 않는다. 테스트마다 롤백한다.
 */
@SpringBootTest
@Transactional
class CollectionDuplicateNameConstraintTest {

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private MemberRepository memberRepository;

	@MockitoSpyBean
	private CollectionRepository collectionRepository;

	private Member me;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		collectionService.createDefaultCollection(me);
	}

	@Test
	void 미리_확인을_지나쳐도_DB_유니크_제약에_걸리면_409다() {
		collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부", null));
		// 동시에 들어온 두 번째 요청이 첫 요청 저장 전에 중복 확인을 마친 상황
		doReturn(false).when(collectionRepository).existsByMemberIdAndName(any(), anyString());

		assertThatThrownBy(() -> collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부", null)))
				.isInstanceOfSatisfying(BusinessException.class, exception ->
						assertThat(exception.getErrorCode()).isEqualTo(CollectionErrorCode.DUPLICATE_COLLECTION_NAME));
	}

	@Test
	void 이름_중복이_아닌_제약_위반은_409로_바꾸지_않는다() {
		DataIntegrityViolationException other = violation("fk_collection_member");
		doThrow(other).when(collectionRepository).saveAndFlush(any(Collection.class));

		assertThatThrownBy(() -> collectionService.create(me.getId(), new CollectionCreateRequest("개발 공부", null)))
				.isSameAs(other);
	}

	@Test
	void 제약_이름은_DB가_붙이는_스키마_표기와_대소문자에_상관없이_알아본다() {
		assertThat(CollectionService.isDuplicateName(violation("uk_collection_member_name"))).isTrue();
		assertThat(CollectionService.isDuplicateName(violation("PUBLIC.UK_COLLECTION_MEMBER_NAME_INDEX_8"))).isTrue();
		assertThat(CollectionService.isDuplicateName(violation("collection.uk_collection_member_name"))).isTrue();
		assertThat(CollectionService.isDuplicateName(violation("fk_collection_member"))).isFalse();
		assertThat(CollectionService.isDuplicateName(new DataIntegrityViolationException("제약 이름 없음"))).isFalse();
	}

	private static DataIntegrityViolationException violation(String constraintName) {
		ConstraintViolationException cause =
				new ConstraintViolationException("제약 위반", new SQLException("제약 위반"), constraintName);
		return new DataIntegrityViolationException("제약 위반", cause);
	}
}

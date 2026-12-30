package com.linkproject.collection.service;

import java.util.List;
import java.util.Locale;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.CollectionDetailResponse;
import com.linkproject.collection.dto.CollectionListResponse;
import com.linkproject.collection.dto.CollectionResponse;
import com.linkproject.collection.dto.CollectionUpdateRequest;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;

import lombok.RequiredArgsConstructor;

/**
 * 서랍 서비스. 권한 검사는 여기서 하고, 모든 메서드는 요청한 회원 ID를 받는다 (기능 명세 1장 설계 원칙).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionService {

	private final CollectionRepository collectionRepository;

	/**
	 * 회원의 기본 서랍 "미분류"를 만들고 ID를 돌려준다.
	 *
	 * <p>회원가입(#11)·관리자 계정 생성(#50)이 회원을 저장한 직후 저장된 회원 객체를 넘겨 호출한다.
	 * 다른 도메인의 Repository를 직접 쓰지 않도록 회원 ID가 아니라 객체를 받는다.
	 * 호출한 쪽의 트랜잭션에 참여하므로, 가입 중 이 메서드나 뒤 작업이 실패하면 회원 저장까지 함께 롤백된다.
	 * 이미 기본 서랍이 있으면 새로 만들지 않고 기존 서랍 ID를 돌려준다 (회원당 기본 서랍 하나).
	 */
	@Transactional
	public Long createDefaultCollection(Member member) {
		return collectionRepository.findDefaultByMemberId(member.getId())
				.orElseGet(() -> collectionRepository.save(Collection.createDefault(member)))
				.getId();
	}

	/**
	 * 서랍 만들기 (COL-01). 이름은 요청에서 앞뒤 공백을 지운 값이고, 대소문자는 구분한다 (D-17).
	 *
	 * <p>미분류를 포함한 내 서랍 중 같은 이름이 있으면 409 DUPLICATE_COLLECTION_NAME,
	 * 미분류를 포함해 이미 100개면 409 COLLECTION_LIMIT_EXCEEDED.
	 * 동시에 만들어도 100개를 넘지 않게, 기본 서랍 행을 먼저 잠그고 개수를 센다.
	 * 미리 확인을 지나쳐도, DB 유니크 제약(회원·이름)에 걸리면 같은 409로 바꾼다.
	 * 다른 제약 위반은 이름 중복이 아니므로 바꾸지 않고 그대로 던진다.
	 * 회원은 기본 서랍에서 꺼내 쓴다 (회원 Repository를 직접 쓰지 않기 위해서, 기본 서랍은 가입 때 반드시 생긴다).
	 */
	@Transactional
	public CollectionDetailResponse create(Long memberId, CollectionCreateRequest request) {
		Member member = getDefaultCollectionForUpdate(memberId).getMember();
		if (collectionRepository.existsByMemberIdAndName(memberId, request.name())) {
			throw new BusinessException(CollectionErrorCode.DUPLICATE_COLLECTION_NAME);
		}
		if (collectionRepository.countByMemberId(memberId) >= Collection.MAX_PER_MEMBER) {
			throw new BusinessException(CollectionErrorCode.COLLECTION_LIMIT_EXCEEDED);
		}
		try {
			Collection saved = collectionRepository.saveAndFlush(
					Collection.create(member, request.name(), request.color()));
			return CollectionDetailResponse.from(saved, 0);
		} catch (DataIntegrityViolationException exception) {
			if (isDuplicateName(exception)) {
				throw new BusinessException(CollectionErrorCode.DUPLICATE_COLLECTION_NAME);
			}
			throw exception;
		}
	}

	/**
	 * 회원·이름 유니크 제약에 걸린 예외인지 확인한다.
	 * DB마다 제약 이름 앞뒤에 스키마·테이블 이름이나 대문자 표기가 붙어서, 대소문자 없이 포함 여부로 본다.
	 */
	static boolean isDuplicateName(DataIntegrityViolationException exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
				return violation.getConstraintName().toLowerCase(Locale.ROOT).contains(Collection.UK_MEMBER_NAME);
			}
		}
		return false;
	}

	/** 내 서랍 목록 (COL-02). 미분류가 맨 위, 나머지는 최근 생성순. 페이징 없음. */
	public CollectionListResponse getMyCollections(Long memberId) {
		List<CollectionResponse> items = collectionRepository.findAllByMemberIdOrderByDefaultFirst(memberId).stream()
				.map(CollectionResponse::from)
				.toList();
		return new CollectionListResponse(items);
	}

	/** 서랍 상세 (COL-03). 없거나 남의 서랍이면 404 COLLECTION_NOT_FOUND. */
	public CollectionDetailResponse getDetail(Long memberId, Long collectionId) {
		return toDetail(getMyCollection(memberId, collectionId));
	}

	/**
	 * 서랍 이름·색상 변경 (COL-04·COL-07). 보낸 값만 바꾸고 미분류도 바꿀 수 있다. 없거나 남의 서랍이면 404 COLLECTION_NOT_FOUND,
	 * 다른 내 서랍과 이름이 같으면 409 DUPLICATE_COLLECTION_NAME. 지금과 같은 이름은 보내도 된다.
	 *
	 * <p>서랍 생성·수정이 겹쳐 같은 이름이 생기지 않게, 생성과 똑같이 기본 서랍 행을 먼저 잠그고 확인한다.
	 * 저장할 때 이름과 색상을 함께 쓰므로, 색상만 바꿀 때도 잠가야 동시에 바꾼 이름을 옛 이름으로 덮어쓰지 않는다.
	 */
	@Transactional
	public CollectionDetailResponse update(Long memberId, Long collectionId, CollectionUpdateRequest request) {
		getDefaultCollectionForUpdate(memberId);
		Collection collection = getMyCollection(memberId, collectionId);
		if (request.name() != null && !request.name().equals(collection.getName())) {
			if (collectionRepository.existsByMemberIdAndName(memberId, request.name())) {
				throw new BusinessException(CollectionErrorCode.DUPLICATE_COLLECTION_NAME);
			}
			collection.rename(request.name());
		}
		if (request.color() != null) {
			collection.changeColor(request.color());
		}
		return toDetail(collection);
	}

	private CollectionDetailResponse toDetail(Collection collection) {
		return CollectionDetailResponse.from(collection, collectionRepository.countLinks(collection.getId()));
	}

	/**
	 * 회원의 기본 서랍. 링크를 추가할 때 서랍 ID가 없으면 여기에 저장한다 (F-LINK-01).
	 * 가입 시 반드시 만들어지므로, 없으면 데이터가 잘못된 것이라 서버 오류로 처리한다.
	 */
	public Collection getDefaultCollection(Long memberId) {
		return collectionRepository.findDefaultByMemberId(memberId)
				.orElseThrow(() -> noDefaultCollection(memberId));
	}

	/** 회원의 기본 서랍을 잠그고 가져온다. 같은 회원의 서랍 생성·수정·삭제를 한 번에 하나씩 처리할 때 쓴다. */
	@Transactional
	public Collection getDefaultCollectionForUpdate(Long memberId) {
		return collectionRepository.findDefaultByMemberIdForUpdate(memberId)
				.orElseThrow(() -> noDefaultCollection(memberId));
	}

	private static IllegalStateException noDefaultCollection(Long memberId) {
		return new IllegalStateException("기본 서랍이 없는 회원입니다. memberId=" + memberId);
	}

	/** 내 서랍 하나. 없거나 남의 서랍이면 존재 자체를 숨기고 404로 처리한다. */
	public Collection getMyCollection(Long memberId, Long collectionId) {
		return collectionRepository.findByIdAndMemberId(collectionId, memberId)
				.orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
	}

	/** 내 서랍을 잠그고 가져온다. 링크 개수 제한을 확인하거나 서랍을 삭제할 때 쓴다. 없거나 남의 서랍이면 404로 처리한다. */
	@Transactional
	public Collection getMyCollectionForUpdate(Long memberId, Long collectionId) {
		return collectionRepository.findByIdAndMemberIdForUpdate(collectionId, memberId)
			.orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
	}
}

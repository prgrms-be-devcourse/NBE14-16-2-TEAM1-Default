package com.linkproject.collection.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.repository.MemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * 서랍 서비스. 권한 검사는 여기서 하고, 모든 메서드는 요청한 회원 ID를 받는다 (기능 명세 1장 설계 원칙).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CollectionService {

	private final CollectionRepository collectionRepository;
	private final MemberRepository memberRepository;

	/**
	 * 회원의 기본 서랍 "미분류"를 만들고 ID를 돌려준다.
	 *
	 * <p>회원가입(#11)·관리자 계정 생성(F-SYS-01)이 회원을 저장한 뒤 호출한다. 호출한 쪽의 트랜잭션에 참여하므로,
	 * 가입 중 이 메서드나 뒤 작업이 실패하면 회원 저장까지 함께 롤백된다.
	 * 이미 기본 서랍이 있으면 새로 만들지 않고 기존 서랍 ID를 돌려준다 (회원당 기본 서랍 하나).
	 * 회원은 조회하지 않고 참조만 걸며, 없는 회원이면 저장할 때 외래 키 제약으로 실패한다.
	 */
	@Transactional
	public Long createDefaultCollection(Long memberId) {
		return collectionRepository.findDefaultByMemberId(memberId)
				.orElseGet(() -> collectionRepository.save(
						Collection.createDefault(memberRepository.getReferenceById(memberId))))
				.getId();
	}

	/**
	 * 회원의 기본 서랍. 링크를 추가할 때 서랍 ID가 없으면 여기에 저장한다 (F-LINK-01).
	 * 가입 시 반드시 만들어지므로, 없으면 데이터가 잘못된 것이라 서버 오류로 처리한다.
	 */
	public Collection getDefaultCollection(Long memberId) {
		return collectionRepository.findDefaultByMemberId(memberId)
				.orElseThrow(() -> new IllegalStateException("기본 서랍이 없는 회원입니다. memberId=" + memberId));
	}

	/** 내 서랍 하나. 없거나 남의 서랍이면 존재 자체를 숨기고 404로 처리한다. */
	public Collection getMyCollection(Long memberId, Long collectionId) {
		return collectionRepository.findByIdAndMemberId(collectionId, memberId)
				.orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
	}
}

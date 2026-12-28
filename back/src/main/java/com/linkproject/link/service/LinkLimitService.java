package com.linkproject.link.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;

import lombok.RequiredArgsConstructor;

/** 서랍별 링크 개수 제한 (LINK-01). 링크 추가·이동·복구·서랍 삭제(이동)가 함께 쓴다. */
@Service
@RequiredArgsConstructor
public class LinkLimitService {

	static final int LIMIT = 100;
	static final int DEFAULT_COLLECTION_LIMIT = 500;

	private final CollectionService collectionService;
	private final LinkRepository linkRepository;

	/**
	 * 서랍을 잠그고, 링크를 adding개 더 담을 수 있는지 확인한다. 넘으면 40932.
	 * 잠금은 트랜잭션이 끝날 때 풀리므로, 링크를 저장하는 트랜잭션 안에서만 부를 수 있다.
	 *
	 * @param adding 새로 담을 링크 수. 이미 그 서랍에 있는 링크는 세지 않는다
	 * @return 잠근 서랍
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Collection lockAndCheck(Long memberId, Long collectionId, int adding) {
		Collection collection = collectionService.getMyCollectionForUpdate(memberId, collectionId);
		int limit = collection.isDefault() ? DEFAULT_COLLECTION_LIMIT : LIMIT;
		if (linkRepository.countActiveByCollectionId(collectionId) + adding > limit) {
			throw new BusinessException(LinkErrorCode.LINK_LIMIT_EXCEEDED);
		}
		return collection;
	}
}

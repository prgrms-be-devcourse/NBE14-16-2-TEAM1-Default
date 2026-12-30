package com.linkproject.collection.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.dto.CollectionDeleteResponse;
import com.linkproject.collection.dto.LinkAction;
import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.exception.CollectionErrorCode;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.entity.Link;
import com.linkproject.link.service.LinkLimitService;
import com.linkproject.link.service.LinkService;

import lombok.RequiredArgsConstructor;

/**
 * 서랍 삭제 (COL-05). 링크 서비스가 {@link CollectionService}를 쓰고 있어서, 서로 물리지 않게 따로 둔다.
 */
@Service
@RequiredArgsConstructor
public class CollectionDeleteService {

	private final CollectionService collectionService;
	private final CollectionRepository collectionRepository;
	private final LinkService linkService;
	private final LinkLimitService linkLimitService;

	/**
	 * 서랍을 지우고 안의 링크를 휴지통이나 미분류로 보낸다. 하나라도 실패하면 아무것도 바뀌지 않는다.
	 *
	 * <p>미분류면 40020, 없거나 남의 서랍이면 40420, 링크가 있는데 처리 방법이 없으면 40021,
	 * 옮길 때 미분류가 가득 차면 40932. 휴지통에 있는 링크만 남은 서랍은 방법을 고르지 않아도 지운다.
	 *
	 * <p>휴지통에 있던 링크와 방금 휴지통으로 옮긴 링크도 미분류 소속으로 바꾼다. 복구하면 미분류로 돌아간다.
	 *
	 * <p>미분류, 지울 서랍 순서로 잠근다. 미분류는 가입할 때 만들어 ID가 가장 작으므로, 서랍을 ID 순서로 잠그는
	 * 링크 복구와 순서가 같다. 지우는 동안 이 서랍에 링크를 추가하는 요청은 기다렸다가 40420을 받는다.
	 *
	 * @param linkAction 링크 처리 방법. 고르지 않았으면 null
	 */
	@Transactional
	public CollectionDeleteResponse delete(Long memberId, Long collectionId, LinkAction linkAction) {
		Collection defaultCollection = collectionService.getDefaultCollectionForUpdate(memberId);
		if (defaultCollection.getId().equals(collectionId)) {
			throw new BusinessException(CollectionErrorCode.DEFAULT_COLLECTION_NOT_DELETABLE);
		}
		collectionService.getMyCollectionForUpdate(memberId, collectionId);

		List<Link> links = collectionRepository.findLinks(collectionId);
		if (!links.isEmpty()) {
			handleLinks(memberId, defaultCollection.getId(), links, linkAction);
		}
		collectionRepository.moveAllLinks(collectionId, defaultCollection.getId());
		collectionRepository.deleteCollection(collectionId);
		return new CollectionDeleteResponse(collectionId, links.size());
	}

	private void handleLinks(Long memberId, Long defaultCollectionId, List<Link> links, LinkAction linkAction) {
		switch (linkAction) {
			case null -> throw new BusinessException(CollectionErrorCode.LINK_ACTION_REQUIRED);
			case DELETE -> linkService.moveToTrash(links);
			case MOVE -> linkLimitService.lockAndCheck(memberId, defaultCollectionId,
					links.stream().map(Link::getId).toList());
		}
	}
}

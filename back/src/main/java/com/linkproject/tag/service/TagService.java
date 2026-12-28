package com.linkproject.tag.service;

import java.util.Locale;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.dto.TagListResponse;
import com.linkproject.tag.dto.TagResponse;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.exception.TagErrorCode;
import com.linkproject.tag.repository.TagRepository;

import lombok.RequiredArgsConstructor;

/** 태그 서비스. 모든 메서드는 요청한 회원 ID를 받아 내 태그만 다룬다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagService {

	private final TagRepository tagRepository;

	/**
	 * 태그 만들기 (TAG-01). 대소문자만 다른 이름도 같은 이름으로 보고 409 DUPLICATE_TAG_NAME,
	 * 이미 50개면 409 TAG_LIMIT_EXCEEDED.
	 *
	 * <p>동시에 만들어도 50개를 넘지 않게, 회원 행을 먼저 잠그고 개수를 센다.
	 * 이름 변경과 겹쳐 미리 확인을 지나쳐도, DB 유니크 제약(회원·이름)에 걸리면 같은 409로 바꾼다.
	 */
	@Transactional
	public TagResponse create(Long memberId, TagCreateRequest request) {
		Member member = tagRepository.findMemberForUpdate(memberId)
			.orElseThrow(() -> new IllegalStateException("없는 회원입니다. memberId=" + memberId));
		if (tagRepository.existsByMemberIdAndNameKey(memberId, Tag.toNameKey(request.name()))) {
			throw new BusinessException(TagErrorCode.DUPLICATE_TAG_NAME);
		}
		if (tagRepository.countByMemberId(memberId) >= Tag.MAX_PER_MEMBER) {
			throw new BusinessException(TagErrorCode.TAG_LIMIT_EXCEEDED);
		}
		try {
			return TagResponse.from(
				tagRepository.saveAndFlush(Tag.create(member, request.name(), request.color())), 0);
		} catch (DataIntegrityViolationException exception) {
			if (isDuplicateName(exception)) {
				throw new BusinessException(TagErrorCode.DUPLICATE_TAG_NAME);
			}
			throw exception;
		}
	}

	/** 내 태그 목록 (TAG-04). 이름순이고 링크가 없는 태그도 나온다. */
	public TagListResponse getMyTags(Long memberId) {
		return new TagListResponse(tagRepository.findAllWithLinkCount(memberId));
	}

	/**
	 * 회원·이름 유니크 제약에 걸린 예외인지 확인한다.
	 * DB마다 제약 이름 앞뒤에 스키마·테이블 이름이나 대문자 표기가 붙어서, 대소문자 없이 포함 여부로 본다.
	 */
	private static boolean isDuplicateName(DataIntegrityViolationException exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
				return violation.getConstraintName().toLowerCase(Locale.ROOT).contains(Tag.UK_MEMBER_NAME_KEY);
			}
		}
		return false;
	}
}

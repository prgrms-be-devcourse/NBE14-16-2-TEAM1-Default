package com.linkproject.reminder.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.service.LinkService;
import com.linkproject.tag.service.LinkTagService;

import lombok.RequiredArgsConstructor;

/** 링크의 읽음 상태와 리마인드 날짜를 바꾼다 (LINK-08, LINK-13). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReminderService {

	private final LinkService linkService;
	private final LinkTagService linkTagService;

	@Transactional
	public LinkDetailResponse changeReadStatus(Long memberId, Long linkId, boolean read) {
		Link link = linkService.findMyLink(memberId, linkId);
		if (read) {
			link.markRead(LocalDateTime.now());
		} else {
			link.markUnread(LocalDate.now());
		}
		return LinkDetailResponse.from(link, linkTagService.getTags(link));
	}

	@Transactional
	public LinkDetailResponse changeRemindDate(Long memberId, Long linkId, LocalDate remindDate) {
		Link link = linkService.findMyLink(memberId, linkId);
		link.changeRemindDate(remindDate);
		return LinkDetailResponse.from(link, linkTagService.getTags(link));
	}
}

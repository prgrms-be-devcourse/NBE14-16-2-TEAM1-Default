package com.linkproject.global.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TestMembersTest {

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LinkService linkService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Test
	void 만든_회원은_기본_서랍을_가진다() {
		Member member = testMembers.create();

		assertThat(collectionService.getDefaultCollection(member.getId()).getMemberId()).isEqualTo(member.getId());
	}

	@Test
	void 여러_명을_만들면_서로_다른_회원이고_닉네임을_정할_수_있다() {
		Member first = testMembers.create();
		Member second = testMembers.create("지민");

		assertThat(second.getId()).isNotEqualTo(first.getId());
		assertThat(second.getNickname()).isEqualTo("지민");
	}

	@Test
	void 다른_회원으로_로그인하면_내_링크_상세는_404다() throws Exception {
		Member me = testMembers.create();
		Member other = testMembers.create();
		Long linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

		mockMvc.perform(get("/api/links/{linkId}", linkId).with(testMembers.loginAs(me)))
			.andExpect(status().isOk());
		mockMvc.perform(get("/api/links/{linkId}", linkId).with(testMembers.loginAs(other)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40430));
	}

	@Test
	void DB에_없는_회원으로_로그인하면_401이다() throws Exception {
		Member member = testMembers.create();
		collectionRepository.delete(collectionService.getDefaultCollection(member.getId()));
		memberRepository.delete(member);
		memberRepository.flush();

		mockMvc.perform(get("/api/links/{linkId}", 1L).with(testMembers.loginAs(member)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40102));
	}
}

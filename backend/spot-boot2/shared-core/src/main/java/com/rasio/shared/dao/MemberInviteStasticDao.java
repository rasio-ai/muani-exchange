package com.rasio.shared.dao;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.MemberInviteStastic;

@Repository
public interface MemberInviteStasticDao extends  BaseDao<MemberInviteStastic> {

	MemberInviteStastic findByMemberId(Long memberId);
	
	// S3: renamed from findById(Long) (clashed with CrudRepository.findById(ID) -> Optional in Spring Data 2.x); same derived query, returns null when absent
	MemberInviteStastic findOneById(Long id);
	
	@Query(value = "select * from member_invite_stastic order by estimated_reward desc limit :count", nativeQuery = true)
	List<MemberInviteStastic> getTopTotalAmount(@Param("count") int count);

	@Query(value = "select * from member_invite_stastic order by level_one desc limit :count", nativeQuery = true)
	List<MemberInviteStastic> getTopInviteCount(@Param("count") int count);
}

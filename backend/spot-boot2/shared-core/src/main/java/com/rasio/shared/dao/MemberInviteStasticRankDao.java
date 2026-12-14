package com.rasio.shared.dao;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.MemberInviteStasticRank;

@Repository
public interface MemberInviteStasticRankDao extends  BaseDao<MemberInviteStasticRank> {

	MemberInviteStasticRank findByMemberId(Long memberId);
	
	// S3: renamed from findById(Long) (clashed with CrudRepository.findById(ID) -> Optional in Spring Data 2.x); same derived query, returns null when absent
	MemberInviteStasticRank findOneById(Long id);
	
	/**
	 * Ambil peringkat terbaru
	 * @param type 0: peringkat harian  1: peringkat mingguan  2: peringkat bulanan
	 * @param count N peringkat teratas
	 * @return
	 */
	@Query(value = "select * from member_invite_stastic_rank where type = :type order by stastic_date desc, level_one desc limit :count", nativeQuery = true)
	List<MemberInviteStasticRank> getLastedRankByType(@Param("type") int type, @Param("count") int count);
}

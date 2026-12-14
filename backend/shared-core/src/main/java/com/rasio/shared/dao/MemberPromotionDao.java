package com.rasio.shared.dao;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.MemberInviteStasticRank;
import com.rasio.shared.entity.MemberPromotion;
import com.rasio.shared.vo.MemberPromotionStasticVO;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
public interface MemberPromotionDao extends BaseDao<MemberPromotion> {
	@Query(value = "select *, count(*) as count from member_promotion where level = :level and create_time > :startDate and create_time < :endDate group by (inviter_id) order by count desc limit :limitNum", nativeQuery = true)
	List<MemberPromotionStasticVO> getInviteGroupByTypeAndDate(@Param("level") int level, @Param("startDate") Date startDate, @Param("endDate") Date endDate, @Param("limitNum") int limitNum);
}

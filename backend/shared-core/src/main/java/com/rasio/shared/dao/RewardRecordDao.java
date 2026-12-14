package com.rasio.shared.dao;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rasio.shared.constant.PromotionRewardType;
import com.rasio.shared.constant.RewardRecordType;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.RewardRecord;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
public interface RewardRecordDao extends BaseDao<RewardRecord> {
    List<RewardRecord> findAllByMemberAndType(Member member, RewardRecordType type);

    @Query(value = "select coin_id , sum(amount) from reward_record where member_id = :memberId and type = :type group by coin_id",nativeQuery = true)
    List<Object[]> getAllPromotionReward(@Param("memberId") long memberId ,@Param("type") int type);
}

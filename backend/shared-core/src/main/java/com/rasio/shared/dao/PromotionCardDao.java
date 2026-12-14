package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.entity.PromotionCard;

public interface PromotionCardDao extends BaseDao<PromotionCard> {
	
	PromotionCard findByCardNo(String cardNo);
	
	List<PromotionCard> findAllByMemberId(Long memberId);

	List<PromotionCard> findAllByMemberIdAndIsFree(long memberId, int isFree);
}

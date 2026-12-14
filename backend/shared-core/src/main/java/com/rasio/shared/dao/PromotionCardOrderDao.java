package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.entity.PromotionCardOrder;

public interface PromotionCardOrderDao extends BaseDao<PromotionCardOrder> {
	List<PromotionCardOrder> findAllByCardIdAndMemberId(Long cardId, Long memberId);
	
	List<PromotionCardOrder> findAllByCardId(Long cardId);


	List<PromotionCardOrder> findAllByMemberIdAndIsFree(long memberId, int isFree);
}

package com.rasio.shared.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.PromotionCard;
import com.rasio.shared.entity.QuickExchange;

import java.util.List;

public interface QuickExchangeDao extends BaseDao<QuickExchange> {
    List<QuickExchange> findAllByMemberId(Long memberId);
}

package com.rasio.shared.dao;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.PromotionRewardType;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.RewardPromotionSetting;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
public interface RewardPromotionSettingDao extends BaseDao<RewardPromotionSetting> {
    RewardPromotionSetting findByStatusAndType(BooleanEnum booleanEnum, PromotionRewardType type);
}

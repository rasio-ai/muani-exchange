package com.rasio.shared.dao;

import com.rasio.shared.constant.ActivityRewardType;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.RewardActivitySetting;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
public interface RewardActivitySettingDao extends BaseDao<RewardActivitySetting> {
    RewardActivitySetting findByStatusAndType(BooleanEnum booleanEnum, ActivityRewardType type);
}

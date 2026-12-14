package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.constant.DepositStatusEnum;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.DepositRecord;
import com.rasio.shared.entity.Member;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/7
 */
public interface DepositRecordDao extends BaseDao<DepositRecord> {
    public DepositRecord findById(String id);

    public List<DepositRecord> findByMemberAndStatus(Member member, DepositStatusEnum status);
}

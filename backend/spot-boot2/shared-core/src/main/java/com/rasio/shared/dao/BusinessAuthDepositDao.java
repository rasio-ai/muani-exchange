package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.BusinessAuthDeposit;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/5
 */
public interface BusinessAuthDepositDao extends BaseDao<BusinessAuthDeposit> {
    public List<BusinessAuthDeposit> findAllByStatus(CommonStatus status);
}

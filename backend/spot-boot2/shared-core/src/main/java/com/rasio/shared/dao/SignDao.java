package com.rasio.shared.dao;

import com.rasio.shared.constant.SignStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Sign;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description:
 * @date 2019/5/311:10
 */
public interface SignDao extends BaseDao<Sign> {
    Sign findByStatus(SignStatus status);
}

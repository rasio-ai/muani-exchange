package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.TransferAddress;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 27 Februari 2020
 */
public interface TransferAddressDao extends BaseDao<TransferAddress> {
    List<TransferAddress> findAllByStatusAndCoin(CommonStatus status, Coin coin);

    TransferAddress findByAddressAndCoin(String address, Coin coin);
}

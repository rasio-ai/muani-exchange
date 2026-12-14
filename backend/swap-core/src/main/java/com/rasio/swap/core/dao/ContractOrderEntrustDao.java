package com.rasio.swap.core.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ContractOrderEntrustDao extends BaseDao<ContractOrderEntrust> {


    /**
     * Ubah status pengembalian komisi
     *
     * @param id
     * @param isReward
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update ContractOrderEntrust o set o.isReward = :isReward where o.id = :id")
    int updateReward(@Param("id") long id, @Param("isReward") int isReward);


    /**
     * Setel dana jaminan posisi short, posisi short tersedia, dan posisi short dibekukan ke nol
     * @param walletId
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=0,wallet.usdtFrozenSellPosition=0,wallet.usdtSellPosition=0 where wallet.id = :walletId")
    void blastSell(@Param("walletId") Long walletId);


}

package com.rasio.swap.core.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.MemberContractWallet;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

public interface MemberContractWalletDao extends BaseDao<MemberContractWallet> {

    /**
     * Cari catatan dompet berdasarkan ID pengguna dan ID kontrak
     * @param memberId
     * @param contractCoin
     * @return
     */
    MemberContractWallet findByMemberIdAndContractCoin(Long memberId, ContractCoin contractCoin);

    /**
     * Tambah saldo dompet
     *
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance = wallet.usdtBalance + :amount where wallet.id = :walletId")
    int increaseUsdtBalance(@Param("walletId") long walletId, @Param("amount") BigDecimal amount);

    /**
     * Kurangi saldo dompet
     *
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance = wallet.usdtBalance - :amount where wallet.id = :walletId and wallet.usdtBalance >= :amount")
    int decreaseUsdtBalance(@Param("walletId") long walletId, @Param("amount") BigDecimal amount);

    /**
     * Bekukan saldo dompet
     *
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance = wallet.usdtBalance - :amount,wallet.usdtFrozenBalance=wallet.usdtFrozenBalance + :amount where wallet.id = :walletId and wallet.usdtBalance >= :amount")
    int freezeUsdtBalance(@Param("walletId") long walletId, @Param("amount") BigDecimal amount);

    /**
     * Lepaskan pembekuan saldo dompet
     *
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance = wallet.usdtBalance + :amount,wallet.usdtFrozenBalance=wallet.usdtFrozenBalance - :amount where wallet.id = :walletId and wallet.usdtFrozenBalance >= :amount")
    int thawUsdtBalance(@Param("walletId") long walletId, @Param("amount") BigDecimal amount);

    /**
     * Kurangi saldo yang dibekukan
     *
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenBalance=wallet.usdtFrozenBalance - :amount where wallet.id = :walletId and wallet.usdtFrozenBalance >= :amount")
    int decreaseUsdtFrozen(@Param("walletId") long walletId, @Param("amount") BigDecimal amount);

    /**
     * Tambah jumlah aset yang dibekukan
     * @param walletId
     * @param amount
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenBalance=wallet.usdtFrozenBalance + :amount where wallet.id = :walletId")
    int increaseUsdtFrozen(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    List<MemberContractWallet> findAllByMemberId(Long id);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount + :amount,wallet.usdtBalance=wallet.usdtBalance - :amount where wallet.id = :walletId and wallet.usdtBalance >= :amount")
    void increaseUsdtBuyPrincipalAmount(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount + :amount,wallet.usdtBalance=wallet.usdtBalance - :amount where wallet.id = :walletId and wallet.usdtBalance >= :amount")
    void increaseUsdtSellPrincipalAmount(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance=wallet.usdtBalance + :amount,wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount - :amount where wallet.id = :walletId and wallet.usdtBuyPrincipalAmount >= :amount")
    void decreaseUsdtBuyPrincipalAmount(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBalance=wallet.usdtBalance + :amount,wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount - :amount where wallet.id = :walletId and wallet.usdtSellPrincipalAmount >= :amount")
    void decreaseUsdtSellPrincipalAmount(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount - :amount where wallet.id = :walletId and wallet.usdtBuyPrincipalAmount >= :amount")
    void decreaseUsdtBuyPrincipalAmountWithoutBalance(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount - :amount where wallet.id = :walletId and wallet.usdtSellPrincipalAmount >= :amount")
    void decreaseUsdtSellPrincipalAmountWithoutBalance(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrice=:avaPrice,wallet.usdtBuyPosition=wallet.usdtBuyPosition + :volume where wallet.id = :walletId")
    void updateUsdtBuyPriceAndPosition(@Param("walletId") Long walletId, @Param("avaPrice") BigDecimal avaPrice, @Param("volume") BigDecimal volume);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrice=:avaPrice,wallet.usdtSellPosition=wallet.usdtSellPosition + :volume where wallet.id = :walletId")
    void updateUsdtSellPriceAndPosition(@Param("walletId") Long walletId, @Param("avaPrice") BigDecimal avaPrice, @Param("volume") BigDecimal volume);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount - :pAmount,wallet.usdtSellPosition=wallet.usdtSellPosition - :volume where wallet.id = :walletId and wallet.usdtSellPrincipalAmount>=:pAmount and wallet.usdtSellPosition>=:volume")
    void decreaseUsdtSellPositionAndPrincipalAmount(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("pAmount") BigDecimal pAmount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount - :pAmount,wallet.usdtBuyPosition=wallet.usdtBuyPosition - :volume where wallet.id = :walletId and wallet.usdtBuyPrincipalAmount>=:pAmount and wallet.usdtBuyPosition>=:volume")
    void decreaseUsdtBuyPositionAndPrincipalAmount(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("pAmount") BigDecimal pAmount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenSellPosition = wallet.usdtFrozenSellPosition + :amount,wallet.usdtSellPosition=wallet.usdtSellPosition - :amount where wallet.id = :walletId and wallet.usdtSellPosition >= :amount")
    int freezeUsdtSellPosition(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenSellPosition = wallet.usdtFrozenSellPosition - :amount,wallet.usdtSellPosition=wallet.usdtSellPosition + :amount where wallet.id = :walletId and wallet.usdtFrozenSellPosition >= :amount")
    void thrawUsdtSellPosition(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenBuyPosition = wallet.usdtFrozenBuyPosition + :amount,wallet.usdtBuyPosition=wallet.usdtBuyPosition - :amount where wallet.id = :walletId and wallet.usdtBuyPosition >= :amount")
    int freezeUsdtBuyPosition(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtFrozenBuyPosition = wallet.usdtFrozenBuyPosition - :amount,wallet.usdtBuyPosition=wallet.usdtBuyPosition + :amount where wallet.id = :walletId and wallet.usdtFrozenBuyPosition >= :amount")
    void thrawUsdtBuyPosition(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyLeverage = :leverage where wallet.id = :walletId")
    void modifyUsdtBuyLeverage(@Param("walletId") Long walletId, @Param("leverage") BigDecimal leverage);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellLeverage = :leverage where wallet.id = :walletId")
    void modifyUsdtSellLeverage(@Param("walletId") Long walletId, @Param("leverage") BigDecimal leverage);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount + :amount,wallet.usdtFrozenBalance=wallet.usdtFrozenBalance - :amount where wallet.id = :walletId and wallet.usdtFrozenBalance >= :amount")
    void increaseUsdtBuyPrincipalAmountWithFrozen(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount + :amount,wallet.usdtFrozenBalance=wallet.usdtFrozenBalance - :amount where wallet.id = :walletId and wallet.usdtFrozenBalance >= :amount")
    void increaseUsdtSellPrincipalAmountWithFrozen(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=wallet.usdtSellPrincipalAmount - :pAmount,wallet.usdtFrozenSellPosition=wallet.usdtFrozenSellPosition - :volume where wallet.id = :walletId and wallet.usdtSellPrincipalAmount>=:pAmount and wallet.usdtFrozenSellPosition>=:volume")
    int decreaseUsdtFrozenSellPositionAndPrincipalAmount(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("pAmount") BigDecimal pAmount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=wallet.usdtBuyPrincipalAmount - :pAmount,wallet.usdtFrozenBuyPosition=wallet.usdtFrozenBuyPosition - :volume where wallet.id = :walletId and wallet.usdtBuyPrincipalAmount>=:pAmount and wallet.usdtFrozenBuyPosition>=:volume")
    int decreaseUsdtFrozenBuyPositionAndPrincipalAmount(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("pAmount") BigDecimal pAmount);

    /* ---- f5c: position take-profit / stop-loss. A price of 0 in :tp/:sl means "none" (never binds a NULL). ---- */

    /** Set (or clear with 0) the long's TP and SL; only while a long exists. */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_buy_tp = case when :tp > 0 then :tp else null end, usdt_buy_sl = case when :sl > 0 then :sl else null end where id = :walletId and usdt_buy_position + usdt_frozen_buy_position > 0", nativeQuery = true)
    int setUsdtBuyTpsl(@Param("walletId") Long walletId, @Param("tp") BigDecimal tp, @Param("sl") BigDecimal sl);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_sell_tp = case when :tp > 0 then :tp else null end, usdt_sell_sl = case when :sl > 0 then :sl else null end where id = :walletId and usdt_sell_position + usdt_frozen_sell_position > 0", nativeQuery = true)
    int setUsdtSellTpsl(@Param("walletId") Long walletId, @Param("tp") BigDecimal tp, @Param("sl") BigDecimal sl);

    /** Attach the TP / SL of a filled open order: a value > 0 replaces the position's, 0 keeps it. */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_buy_tp = case when :tp > 0 then :tp else usdt_buy_tp end, usdt_buy_sl = case when :sl > 0 then :sl else usdt_buy_sl end where id = :walletId", nativeQuery = true)
    int attachUsdtBuyTpsl(@Param("walletId") Long walletId, @Param("tp") BigDecimal tp, @Param("sl") BigDecimal sl);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_sell_tp = case when :tp > 0 then :tp else usdt_sell_tp end, usdt_sell_sl = case when :sl > 0 then :sl else usdt_sell_sl end where id = :walletId", nativeQuery = true)
    int attachUsdtSellTpsl(@Param("walletId") Long walletId, @Param("tp") BigDecimal tp, @Param("sl") BigDecimal sl);

    /**
     * The one gate of a TP/SL close: clears both levels and locks :volume contracts, only while the level that fired is
     * still set and the contracts are free. A second trigger (another tick, another feed thread) gets 0 rows.
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_buy_tp = null, usdt_buy_sl = null, usdt_buy_position = usdt_buy_position - :volume, usdt_frozen_buy_position = usdt_frozen_buy_position + :volume where id = :walletId and :volume > 0 and usdt_buy_position >= :volume and (usdt_buy_tp = :level or usdt_buy_sl = :level)", nativeQuery = true)
    int claimUsdtBuyTpsl(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("level") BigDecimal level);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_sell_tp = null, usdt_sell_sl = null, usdt_sell_position = usdt_sell_position - :volume, usdt_frozen_sell_position = usdt_frozen_sell_position + :volume where id = :walletId and :volume > 0 and usdt_sell_position >= :volume and (usdt_sell_tp = :level or usdt_sell_sl = :level)", nativeQuery = true)
    int claimUsdtSellTpsl(@Param("walletId") Long walletId, @Param("volume") BigDecimal volume, @Param("level") BigDecimal level);

    /** A side with no contracts left (open or locked) keeps no TP/SL, and (swaphours) no accumulated swap. */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_buy_tp = case when usdt_buy_position + usdt_frozen_buy_position > 0 then usdt_buy_tp else null end, usdt_buy_sl = case when usdt_buy_position + usdt_frozen_buy_position > 0 then usdt_buy_sl else null end, usdt_sell_tp = case when usdt_sell_position + usdt_frozen_sell_position > 0 then usdt_sell_tp else null end, usdt_sell_sl = case when usdt_sell_position + usdt_frozen_sell_position > 0 then usdt_sell_sl else null end, usdt_buy_swap = case when usdt_buy_position + usdt_frozen_buy_position > 0 then usdt_buy_swap else null end, usdt_sell_swap = case when usdt_sell_position + usdt_frozen_sell_position > 0 then usdt_sell_swap else null end where id = :walletId", nativeQuery = true)
    int clearTpslIfFlat(@Param("walletId") Long walletId);

    /* ---- swaphours: daily swap. All three run inside SwapChargeService.charge (one transaction). ---- */

    /**
     * Row lock on the wallet for the rest of the charge transaction (a locking read sees the latest committed row):
     * [free USDT, long contracts held (free + locked), short contracts held, contract size].
     */
    @Query(value = "select usdt_balance, usdt_buy_position + usdt_frozen_buy_position, usdt_sell_position + usdt_frozen_sell_position, usdt_share_number from member_contract_wallet where id = :walletId for update", nativeQuery = true)
    List<Object[]> lockForSwap(@Param("walletId") Long walletId);

    /**
     * The idempotency gate: one row per (rollover day, wallet, side), UNIQUE. 0 rows = that position was already
     * charged for that day (a re-run, a restart, a second instance), and nothing else may happen.
     * :day is a 'yyyy-MM-dd' string (no JDBC time-zone shift). due = the computed swap, amount = what was applied.
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "insert ignore into contract_swap_charge (rollover_date, wallet_id, side, contract_id, member_id, volume, price, rate, days, due, amount, create_time) values (:day, :walletId, :side, :contractId, :memberId, :volume, :price, :rate, :days, :due, :amount, utc_timestamp())", nativeQuery = true)
    int claimSwapCharge(@Param("day") String day, @Param("walletId") Long walletId, @Param("side") String side, @Param("contractId") Long contractId,
                        @Param("memberId") Long memberId, @Param("volume") BigDecimal volume, @Param("price") BigDecimal price, @Param("rate") BigDecimal rate,
                        @Param("days") int days, @Param("due") BigDecimal due, @Param("amount") BigDecimal amount);

    /** Apply :amount (signed) to the free USDT and the long's accumulated swap; never below 0, only while the long is held. */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_balance = usdt_balance + :amount, usdt_buy_swap = coalesce(usdt_buy_swap, 0) + :amount where id = :walletId and usdt_balance + :amount >= 0 and usdt_buy_position + usdt_frozen_buy_position > 0", nativeQuery = true)
    int applyUsdtBuySwap(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query(value = "update member_contract_wallet set usdt_balance = usdt_balance + :amount, usdt_sell_swap = coalesce(usdt_sell_swap, 0) + :amount where id = :walletId and usdt_balance + :amount >= 0 and usdt_sell_position + usdt_frozen_sell_position > 0", nativeQuery = true)
    int applyUsdtSellSwap(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Query(value = "select * from member_contract_wallet as wallet where (wallet.usdt_buy_position > 0 or wallet.usdt_sell_position > 0 or wallet.usdt_frozen_buy_position > 0 or wallet.usdt_frozen_sell_position > 0) and wallet.contract_id=:contractId", nativeQuery = true)
    List<MemberContractWallet> findAllNeedSync(@Param("contractId") Long contractId);

    /**
     * Setel dana jaminan posisi long, posisi long tersedia, dan posisi long dibekukan ke nol
     * @param walletId
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtBuyPrincipalAmount=0,wallet.usdtFrozenBuyPosition=0,wallet.usdtBuyPosition=0,wallet.usdtBuyTp=null,wallet.usdtBuySl=null,wallet.usdtBuySwap=null where wallet.id = :walletId")
    void blastBuy(@Param("walletId") Long walletId);

    /**
     * Setel dana jaminan posisi short, posisi short tersedia, dan posisi short dibekukan ke nol
     * @param walletId
     */
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellPrincipalAmount=0,wallet.usdtFrozenSellPosition=0,wallet.usdtSellPosition=0,wallet.usdtSellTp=null,wallet.usdtSellSl=null,wallet.usdtSellSwap=null where wallet.id = :walletId")
    void blastSell(@Param("walletId") Long walletId);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtShareNumber=:shareNumber where wallet.id = :walletId")
    void updateShareNumber(@Param("walletId") Long walletId, @Param("shareNumber") BigDecimal shareNumber);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtProfit=wallet.usdtProfit+:amount where wallet.id = :walletId")
    void increaseUsdtProfit(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtLoss=wallet.usdtLoss+:amount where wallet.id = :walletId")
    void increaseUsdtLoss(@Param("walletId") Long walletId, @Param("amount") BigDecimal amount);

    //Sesuaikan leverage kontrak
    @Transactional(rollbackFor = Exception.class)
    @Modifying
    @Query("update MemberContractWallet wallet set wallet.usdtSellLeverage = :leverage ,wallet.usdtBuyLeverage= :leverage  where wallet.id = :walletId")
    void updateUsdtBuyAndSellLeverage(@Param("walletId") Long walletId, @Param("leverage") BigDecimal leverage);

}

package com.rasio.swap.trading.service;

import com.rasio.shared.service.WalletTransRecordService;
import com.rasio.swap.core.service.ContractOrderEntrustService;

import com.rasio.shared.constant.WalletType;
import com.rasio.swap.core.dao.MemberContractWalletDao;
import com.rasio.shared.dao.MemberWalletDao;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.shared.entity.WalletTransRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Every USDT move between spot (member_wallet) and a futures wallet (member_contract_wallet).
 * Each public method is one DB transaction (the DAO methods are REQUIRED, so they join it). Every update is the
 * guarded SQL of the DAO; one that hits 0 rows throws FundsException and rolls the whole method back.
 * Callers must go through the Spring proxy (inject this bean, never call these methods from inside this class).
 */
@Service
public class SwapFundsService {

    /** Rolls the transaction back. The message is the i18n key for the client. */
    public static class FundsException extends RuntimeException {
        public FundsException(String messageKey) {
            super(messageKey);
        }
    }

    @Autowired
    private MemberWalletDao memberWalletDao;
    @Autowired
    private MemberContractWalletDao contractWalletDao;
    @Autowired
    private WalletTransRecordService walletTransRecordService;
    @Autowired
    private ContractOrderEntrustService contractOrderEntrustService;

    @Transactional(rollbackFor = Exception.class)
    public void spotToSwap(long memberId, long spotWalletId, long contractWalletId, BigDecimal amount) {
        need(memberWalletDao.decreaseBalance(spotWalletId, amount), "WALLET_NOT_AMOUNT_OUT");
        need(contractWalletDao.increaseUsdtBalance(contractWalletId, amount), "NO_IN_OUT_WALLET");
        record(memberId, amount, WalletType.SPOT, WalletType.SWAP);
    }

    @Transactional(rollbackFor = Exception.class)
    public void swapToSpot(long memberId, long contractWalletId, long spotWalletId, BigDecimal amount) {
        need(contractWalletDao.decreaseUsdtBalance(contractWalletId, amount), "WALLET_NOT_AMOUNT_OUT");
        need(memberWalletDao.increaseBalance(spotWalletId, amount), "NO_IN_OUT_WALLET");
        record(memberId, amount, WalletType.SWAP, WalletType.SPOT);
    }

    /**
     * Open order, all or nothing: first pull {@code pull} USDT from the member's spot wallet into the contract wallet
     * (pull 0 = the contract wallet already covers it; spotWalletId is then ignored), then freeze margin + fee
     * (freeze 0 = plan order, nothing frozen), then save the entrust. Spot short -> nothing changes.
     */
    @Transactional(rollbackFor = Exception.class)
    public ContractOrderEntrust openOrder(ContractOrderEntrust order, long contractWalletId, BigDecimal freeze,
                                          Long spotWalletId, BigDecimal pull) {
        if (pull.signum() > 0) {
            need(memberWalletDao.decreaseBalance(spotWalletId, pull), "SWAP_BALANCE_NOT_ENOUGH");
            need(contractWalletDao.increaseUsdtBalance(contractWalletId, pull), "SWAP_BALANCE_NOT_ENOUGH");
            record(order.getMemberId(), pull, WalletType.SPOT, WalletType.SWAP);
        }
        if (freeze.signum() > 0) {
            need(contractWalletDao.freezeUsdtBalance(contractWalletId, freeze), "SWAP_BALANCE_NOT_ENOUGH");
        }
        return contractOrderEntrustService.save(order);
    }

    /**
     * USDT to pull from spot so the open check passes: 0 when the wallet covers {@code required}. Rounded UP to the
     * contract column scale (decimal 18,8) so the stored credit is never below what the freeze needs.
     * "Usable" is the open check that was in OrderController: FIXED = free balance; CROSSED = free balance, reduced
     * by (long uPnL + short uPnL + long margin) when that sum is negative. Margin math is not changed.
     */
    public static BigDecimal shortfall(MemberContractWallet w, BigDecimal required, BigDecimal currentPrice) {
        BigDecimal usable = w.getUsdtBalance();
        if (w.getUsdtPattern() == ContractOrderPattern.CROSSED) {
            BigDecimal equity = BigDecimal.ZERO;
            if (w.getUsdtBuyPrice().signum() > 0 && w.getUsdtBuyPosition().signum() > 0) {
                equity = equity.add(currentPrice.subtract(w.getUsdtBuyPrice()).multiply(w.getUsdtBuyPosition().add(w.getUsdtFrozenBuyPosition())).multiply(w.getUsdtShareNumber()));
            }
            if (w.getUsdtSellPrice().signum() > 0 && w.getUsdtSellPosition().signum() > 0) {
                equity = equity.add(w.getUsdtSellPrice().subtract(currentPrice).multiply(w.getUsdtSellPosition().add(w.getUsdtFrozenSellPosition())).multiply(w.getUsdtShareNumber()));
            }
            equity = equity.add(w.getUsdtBuyPrincipalAmount());
            if (equity.signum() < 0) usable = usable.add(equity);
        }
        BigDecimal gap = required.subtract(usable);
        return gap.signum() > 0 ? gap.setScale(8, RoundingMode.CEILING) : BigDecimal.ZERO;
    }

    private static void need(int rows, String messageKey) {
        if (rows != 1) throw new FundsException(messageKey);
    }

    private void record(long memberId, BigDecimal amount, WalletType from, WalletType to) {
        WalletTransRecord record = new WalletTransRecord();
        record.setAmount(amount);
        record.setUnit("USDT");
        record.setSource(from);
        record.setTarget(to);
        record.setMemberId(memberId);
        walletTransRecordService.save(record);
    }
}

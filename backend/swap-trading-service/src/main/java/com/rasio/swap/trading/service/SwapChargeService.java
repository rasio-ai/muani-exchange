package com.rasio.swap.trading.service;

import com.rasio.shared.service.MemberTransactionService;

import com.rasio.shared.constant.TransactionType;
import com.rasio.swap.core.dao.MemberContractWalletDao;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.util.DateUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * swaphours: the daily swap (overnight financing) of ONE position side, all or nothing in one DB transaction:
 * lock the wallet row, claim (rollover day, wallet, side) in contract_swap_charge (UNIQUE: a second claim is 0 rows and
 * stops here), apply the amount to the free USDT and the side's accumulated swap (guarded: never below 0), write the
 * SWAP ledger row (member_transaction). Callers go through the Spring proxy (SwapRolloverJob).
 */
@Service
public class SwapChargeService {
    private static final Logger logger = LoggerFactory.getLogger(SwapChargeService.class);

    public enum Outcome { CHARGED, ALREADY, FLAT }

    /** What one charge did. due = the computed swap, amount = what moved (a charge is capped at the free USDT). */
    public static class Result {
        public final Outcome outcome;
        public final BigDecimal due, amount;
        Result(Outcome o, BigDecimal due, BigDecimal amount) { this.outcome = o; this.due = due; this.amount = amount; }
    }

    @Autowired
    private MemberContractWalletDao walletDao;
    @Autowired
    private MemberTransactionService memberTransactionService;

    /**
     * Swap of a position: contracts x contract size x price x rate% x days, cut toward zero to 8 dp (never charges or
     * credits more than the exact value). rate is % of notional per day, negative = charged.
     */
    public static BigDecimal due(BigDecimal contracts, BigDecimal share, BigDecimal price, BigDecimal ratePct, int days) {
        return contracts.multiply(share).multiply(price).multiply(ratePct).multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.DOWN);
    }

    /** A credit is paid in full; a charge takes at most the free USDT (never a negative balance). */
    public static BigDecimal applied(BigDecimal due, BigDecimal free) {
        if (due.signum() >= 0) return due;
        BigDecimal avail = free == null || free.signum() < 0 ? BigDecimal.ZERO : free;
        return due.negate().compareTo(avail) <= 0 ? due : avail.negate();
    }

    @Transactional(rollbackFor = Exception.class)
    public Result charge(String day, long walletId, long memberId, long contractId, String symbol, boolean isLong,
                         BigDecimal price, BigDecimal ratePct, int days) {
        List<Object[]> rows = walletDao.lockForSwap(walletId);
        if (rows == null || rows.isEmpty()) return new Result(Outcome.FLAT, BigDecimal.ZERO, BigDecimal.ZERO);
        Object[] r = rows.get(0);
        BigDecimal free = dec(r[0]), held = dec(isLong ? r[1] : r[2]), share = dec(r[3]);
        // sized from the locked row, not the engine's copy: a close that committed first leaves nothing to charge
        if (held.signum() <= 0) return new Result(Outcome.FLAT, BigDecimal.ZERO, BigDecimal.ZERO);
        BigDecimal due = due(held, share, price, ratePct, days);
        BigDecimal amount = applied(due, free);
        String side = isLong ? "LONG" : "SHORT";
        if (walletDao.claimSwapCharge(day, walletId, side, contractId, memberId, held, price, ratePct, days, due, amount) != 1) {
            return new Result(Outcome.ALREADY, due, BigDecimal.ZERO);
        }
        if (amount.compareTo(due) != 0) {
            logger.warn("swap {} wallet {} {} {}: due {} but only {} free, applied {}", day, walletId, symbol, side, due, free, amount);
        }
        if (amount.signum() != 0) {
            int n = isLong ? walletDao.applyUsdtBuySwap(walletId, amount) : walletDao.applyUsdtSellSwap(walletId, amount);
            if (n != 1) throw new IllegalStateException("swap apply hit " + n + " rows, wallet " + walletId); // rolls the claim back
            MemberTransaction t = new MemberTransaction();
            t.setMemberId(memberId);
            t.setAmount(amount);
            t.setSymbol("USDT");
            t.setType(TransactionType.SWAP);
            t.setAddress(symbol + " " + side + " " + day + (days > 1 ? " x" + days : ""));
            t.setFee(BigDecimal.ZERO);
            t.setRealFee("0");
            t.setDiscountFee("0");
            t.setCreateTime(DateUtil.getCurrentDate());
            memberTransactionService.save(t);
        }
        return new Result(Outcome.CHARGED, due, amount);
    }

    private static BigDecimal dec(Object o) {
        if (o == null) return BigDecimal.ZERO;
        return o instanceof BigDecimal ? (BigDecimal) o : new BigDecimal(o.toString());
    }
}

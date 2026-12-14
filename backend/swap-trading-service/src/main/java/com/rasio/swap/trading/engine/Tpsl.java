package com.rasio.swap.trading.engine;

import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.MemberContractWallet;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * f5c position take-profit / stop-loss rules (pure). Prices are the engine's single nowPrice, the same price that fills
 * orders and drives liquidation (no bid/ask in the engine; spread is applied at the fill).
 * <ul>
 * <li>long: TP when price >= tp, SL when price <= sl; short mirrored (TP when price <= tp, SL when price >= sl).</li>
 * <li>valid: long tp > entry > sl, short tp < entry < sl; and at the SL price the position is not already liquidated.</li>
 * </ul>
 */
public final class Tpsl {
    public static final String TP_SIDE = "TPSL_TP_SIDE", SL_SIDE = "TPSL_SL_SIDE", SL_LIQ = "TPSL_SL_LIQ";

    private Tpsl() {
    }

    static boolean set(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    /** The level that fires at {@code price} (TP first), or null. */
    public static BigDecimal firedLevel(boolean isLong, BigDecimal tp, BigDecimal sl, BigDecimal price) {
        if (price == null || price.signum() <= 0) return null;
        if (set(tp) && (isLong ? price.compareTo(tp) >= 0 : price.compareTo(tp) <= 0)) return tp;
        if (set(sl) && (isLong ? price.compareTo(sl) <= 0 : price.compareTo(sl) >= 0)) return sl;
        return null;
    }

    /** i18n key of the first broken rule against the entry (or expected fill) price, null when valid. 0/null = none. */
    public static String validate(boolean isLong, BigDecimal entry, BigDecimal tp, BigDecimal sl) {
        if (set(tp) && (isLong ? tp.compareTo(entry) <= 0 : tp.compareTo(entry) >= 0)) return TP_SIDE;
        if (set(sl) && (isLong ? sl.compareTo(entry) >= 0 : sl.compareTo(entry) <= 0)) return SL_SIDE;
        return null;
    }

    /**
     * True when ContractCoinMatch.processBlastCheck would liquidate this wallet's {@code isLong} side at {@code price}
     * (same formulas, same 8 dp ROUND_DOWN; FIXED checks that side, CROSSED the whole pair wallet).
     */
    public static boolean liquidatedAt(MemberContractWallet w, ContractCoin coin, boolean isLong, BigDecimal price) {
        BigDecimal mmr = coin.getMaintenanceMarginRate(), cf = coin.getCloseFee(), share = w.getUsdtShareNumber();
        BigDecimal bq = w.getUsdtBuyPosition().add(w.getUsdtFrozenBuyPosition());
        BigDecimal sq = w.getUsdtSellPosition().add(w.getUsdtFrozenSellPosition());
        if (w.getUsdtPattern() == ContractOrderPattern.FIXED) {
            BigDecimal q = isLong ? bq : sq, avg = isLong ? w.getUsdtBuyPrice() : w.getUsdtSellPrice();
            BigDecimal lev = isLong ? w.getUsdtBuyLeverage() : w.getUsdtSellLeverage();
            BigDecimal princ = isLong ? w.getUsdtBuyPrincipalAmount() : w.getUsdtSellPrincipalAmount();
            if (avg.signum() <= 0 || q.signum() <= 0 || lev.signum() <= 0) return false;
            BigDecimal pl = (isLong ? price.subtract(avg) : avg.subtract(price)).multiply(q).multiply(share);
            if (pl.signum() >= 0) return false;
            BigDecimal need = q.multiply(share).multiply(price).divide(lev, 8, RoundingMode.DOWN);
            if (need.signum() <= 0) return false;
            BigDecimal rate = pl.add(princ).subtract(princ.multiply(cf)).divide(need, 8, RoundingMode.DOWN);
            return rate.compareTo(mmr) <= 0;
        }
        BigDecimal bpl = w.getUsdtBuyPrice().signum() > 0 ? price.subtract(w.getUsdtBuyPrice()).multiply(bq).multiply(share) : BigDecimal.ZERO;
        BigDecimal spl = w.getUsdtSellPrice().signum() > 0 ? w.getUsdtSellPrice().subtract(price).multiply(sq).multiply(share) : BigDecimal.ZERO;
        if (bpl.add(spl).signum() >= 0) return false;
        if (w.getUsdtBuyLeverage().signum() <= 0 || w.getUsdtSellLeverage().signum() <= 0) return false;
        BigDecimal bpv = bq.multiply(share).multiply(price).divide(w.getUsdtBuyLeverage(), 8, RoundingMode.DOWN);
        BigDecimal spv = sq.multiply(share).multiply(price).divide(w.getUsdtSellLeverage(), 8, RoundingMode.DOWN);
        if (bpv.add(spv).signum() <= 0) return false;
        BigDecimal fees = bq.add(sq).multiply(share).multiply(price).multiply(cf);
        BigDecimal rate = bpl.add(spl).add(w.getUsdtBuyPrincipalAmount()).add(w.getUsdtSellPrincipalAmount())
                .add(w.getUsdtBalance()).add(w.getUsdtFrozenBalance()).subtract(fees).divide(bpv.add(spv), 8, RoundingMode.DOWN);
        return rate.compareTo(mmr) <= 0;
    }

    /** The wallet as it would be right after an open of {@code volume} fills at {@code price} (placement-time SL check). */
    public static MemberContractWallet afterOpen(MemberContractWallet w, ContractCoin coin, boolean isLong, BigDecimal volume,
                                                 BigDecimal price, BigDecimal margin, BigDecimal fee) {
        MemberContractWallet n = new MemberContractWallet();
        n.setUsdtPattern(w.getUsdtPattern());
        n.setUsdtShareNumber(coin.getShareNumber());
        n.setUsdtBalance(w.getUsdtBalance().subtract(margin).subtract(fee).max(BigDecimal.ZERO));
        n.setUsdtFrozenBalance(w.getUsdtFrozenBalance());
        n.setUsdtBuyLeverage(w.getUsdtBuyLeverage());
        n.setUsdtSellLeverage(w.getUsdtSellLeverage());
        n.setUsdtBuyPosition(w.getUsdtBuyPosition());
        n.setUsdtFrozenBuyPosition(w.getUsdtFrozenBuyPosition());
        n.setUsdtBuyPrice(w.getUsdtBuyPrice());
        n.setUsdtBuyPrincipalAmount(w.getUsdtBuyPrincipalAmount());
        n.setUsdtSellPosition(w.getUsdtSellPosition());
        n.setUsdtFrozenSellPosition(w.getUsdtFrozenSellPosition());
        n.setUsdtSellPrice(w.getUsdtSellPrice());
        n.setUsdtSellPrincipalAmount(w.getUsdtSellPrincipalAmount());
        BigDecimal q = isLong ? n.getUsdtBuyPosition().add(n.getUsdtFrozenBuyPosition()) : n.getUsdtSellPosition().add(n.getUsdtFrozenSellPosition());
        BigDecimal avg = isLong ? n.getUsdtBuyPrice() : n.getUsdtSellPrice();
        BigDecimal newAvg = q.multiply(avg).add(volume.multiply(price)).divide(q.add(volume), 8, RoundingMode.DOWN);
        if (isLong) {
            n.setUsdtBuyPosition(n.getUsdtBuyPosition().add(volume));
            n.setUsdtBuyPrice(newAvg);
            n.setUsdtBuyPrincipalAmount(n.getUsdtBuyPrincipalAmount().add(margin));
        } else {
            n.setUsdtSellPosition(n.getUsdtSellPosition().add(volume));
            n.setUsdtSellPrice(newAvg);
            n.setUsdtSellPrincipalAmount(n.getUsdtSellPrincipalAmount().add(margin));
        }
        return n;
    }
}

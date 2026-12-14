package com.rasio.swap.trading.job;

import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.trading.service.SwapChargeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * swaphours: daily swap of every open position of a contract with a swap rate (the CFDs; crypto perps have none).
 * Every minute: once the UTC clock is past tm.swap.rollover-utc (21:00), each such contract whose rollover of today is
 * not marked done (contract_swap_rollover, UNIQUE contract + day) is charged at its engine price: per position side
 * one SwapChargeService transaction, itself guarded by contract_swap_charge (UNIQUE day + wallet + side). So a re-run,
 * a restart or a second instance never charges twice; a stale price skips the contract and the next minute retries.
 * Rollover days Monday..Friday (Exness: none on Saturday / Sunday, the weekend is the triple day's 3x).
 * ponytail: a rollover missed for a whole UTC day (service down from 21:00 to 24:00) is not back-filled; add a
 * catch-up over the last N days when that matters. run(true) (the loopback test hook only) ignores the time gate.
 */
@Component
public class SwapRolloverJob {
    private static final Logger logger = LoggerFactory.getLogger(SwapRolloverJob.class);

    @Value("${tm.swap.rollover-utc:21:00}")
    private String rolloverUtc = "21:00";

    @Autowired
    private ContractCoinService contractCoinService;
    @Autowired
    private MemberContractWalletService memberContractWalletService;
    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory;
    @Autowired
    private SwapChargeService swapChargeService;

    Clock clock = Clock.systemUTC();

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void tick() {
        try {
            run(false);
        } catch (RuntimeException e) {
            logger.error("swap rollover tick failed", e);
        }
    }

    public static boolean chargeDay(LocalDate day) {
        return day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    /** 3 on the contract's triple day (ISO 1 = Monday .. 7 = Sunday), else 1. */
    public static int days(ContractCoin c, LocalDate day) {
        return c.getSwapTripleDay() != null && c.getSwapTripleDay() == day.getDayOfWeek().getValue() ? 3 : 1;
    }

    static boolean hasSwap(ContractCoin c) {
        return c.getSwapLong() != null || c.getSwapShort() != null;
    }

    public String run(boolean force) { return run(force, null); }

    /**
     * One pass. {@code force} skips only the time-of-day gate (same day key, same per-position guards).
     * {@code wallets} (null = every position) limits it to those wallet ids and then never marks a contract done, so
     * the scheduled run of that day still charges everyone else; the claimed wallets are not charged again that day.
     * Synchronized: the scheduler and the test hook never interleave. Returns the day key, or null when not a rollover.
     */
    public synchronized String run(boolean force, java.util.Set<Long> wallets) {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(java.time.ZoneOffset.UTC));
        if (!force && now.toLocalTime().isBefore(LocalTime.parse(rolloverUtc))) return null;
        LocalDate day = now.toLocalDate();
        if (!chargeDay(day)) return null;
        for (ContractCoin c : contractCoinService.findAllEnabled()) {
            if (hasSwap(c)) rollContract(c, day, wallets);
        }
        return day.toString();
    }

    void rollContract(ContractCoin c, LocalDate day, java.util.Set<Long> only) {
        String key = day.toString();
        if (only == null && contractCoinService.swapRolloverDone(c.getId(), key)) return;
        ContractCoinMatch match = contractCoinMatchFactory.getContractCoinMatch(c.getSymbol());
        if (match == null) {
            logger.warn("swap rollover {} {}: no engine, retry next minute", key, c.getSymbol());
            return;
        }
        if (match.usesSharedUsdt()) return;
        if (match.isPriceStale()) {
            logger.warn("swap rollover {} {} skipped: price feed stale, retry next minute", key, c.getSymbol());
            return;
        }
        BigDecimal price = match.getNowPrice();
        int days = days(c, day);
        int charged = 0;
        BigDecimal total = BigDecimal.ZERO;
        boolean failed = false;
        for (MemberContractWallet w : memberContractWalletService.findAllNeedSync(c)) {
            if (only != null && !only.contains(w.getId())) continue;
            boolean touched = false;
            for (boolean isLong : new boolean[]{true, false}) {
                BigDecimal rate = isLong ? c.getSwapLong() : c.getSwapShort();
                if (rate == null || rate.signum() == 0) continue;
                BigDecimal held = isLong ? w.getUsdtBuyPosition().add(w.getUsdtFrozenBuyPosition()) : w.getUsdtSellPosition().add(w.getUsdtFrozenSellPosition());
                if (held.signum() <= 0) continue;
                try {
                    SwapChargeService.Result r = swapChargeService.charge(key, w.getId(), w.getMemberId(), c.getId(), c.getSymbol(), isLong, price, rate, days);
                    if (r.outcome == SwapChargeService.Outcome.CHARGED) {
                        charged++;
                        total = total.add(r.amount);
                        touched = true;
                        logger.info("swap {} {} wallet {} {}: rate {}% x{} at {} = {} applied {}", key, c.getSymbol(), w.getId(), isLong ? "long" : "short", rate, days, price, r.due, r.amount);
                    }
                } catch (RuntimeException e) {
                    failed = true; // rolled back; this contract is retried next minute (the done positions are claimed)
                    logger.error("swap {} {} wallet {} failed", key, c.getSymbol(), w.getId(), e);
                }
            }
            if (touched) match.memberWalletChange(w.getId()); // the engine's copy (cross liquidation reads usdtBalance)
        }
        if (failed || only != null) {
            if (only != null) logger.info("swap rollover {} {} for wallets {} at {}: {} positions, total {} (contract not marked)", key, c.getSymbol(), only, price, charged, total);
            return;
        }
        contractCoinService.markSwapRolloverDone(c.getId(), key, price, charged, total);
        logger.info("swap rollover {} {} done at {}: {} positions, total {}", key, c.getSymbol(), price, charged, total);
    }
}

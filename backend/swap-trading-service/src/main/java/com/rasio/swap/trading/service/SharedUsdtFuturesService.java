package com.rasio.swap.trading.service;

import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.WalletTransRecord;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.MemberContractWallet;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.constant.WalletType;
import com.rasio.swap.trading.consumer.MemberConsumer;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.trading.engine.Tpsl;

import com.rasio.shared.util.DateUtil;
import com.rasio.swap.core.util.GeneratorUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.PostConstruct;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import static com.rasio.swap.core.entity.ContractOrderDirection.BUY;
import static com.rasio.swap.core.entity.ContractOrderDirection.SELL;
import static com.rasio.swap.core.entity.ContractOrderEntrustStatus.*;
import static com.rasio.swap.core.entity.ContractOrderEntrustType.CLOSE;
import static com.rasio.swap.core.entity.ContractOrderEntrustType.OPEN;
import static com.rasio.swap.core.entity.ContractOrderPattern.CROSSED;
import static com.rasio.swap.core.entity.ContractOrderPattern.FIXED;
import static com.rasio.swap.core.entity.ContractOrderType.*;
import static java.math.BigDecimal.ZERO;

/** Classic USDT-M. Cash belongs to the member; holds belong to pending orders and position sides. */
@Service
@Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRES_NEW)
public class SharedUsdtFuturesService {
    private static final List<String> SYMBOLS = Arrays.asList("BTC/USDT", "ETH/USDT", "LTC/USDT", "SOL/USDT");
    private static final String FUNDS = "SWAP_BALANCE_NOT_ENOUGH", STALE = "PRICE_STALE", INVALID = "ILLEGAL_ARGUMENT";
    private static final BigDecimal USDT_STEP = new BigDecimal("0.00000001");
    private static final BigDecimal TRANSFER_MAX = new BigDecimal("9999999999.99999999");
    private static final BigDecimal LEGACY_DECIMAL_MAX = TRANSFER_MAX; // Stored lots, entry, margin and fees use DECIMAL(18,8).
    private static final BigDecimal POOL_MAX = new BigDecimal("999999999999999999.99999999");
    private static final String SPOT_OWNER = " WHERE id=? AND member_id=? AND EXISTS "
            + "(SELECT 1 FROM coin c WHERE c.name=member_wallet.coin_id AND BINARY c.unit='USDT')";
    private final JdbcTemplate sql;
    private final ContractCoinMatchFactory matches;
    @PersistenceContext private EntityManager em;
    @Value("${tm.futures.shared-usdt:false}") private boolean activate;
    private Set<Long> eligible = Collections.emptySet();
    private BigDecimal spotMax;

    public SharedUsdtFuturesService(JdbcTemplate sql, ContractCoinMatchFactory matches) {
        this.sql = sql;
        this.matches = matches;
    }

    @PostConstruct
    void loadCutover() {
        // MySQL DDL is an explicit operator step. Existing deployments without the marker stay legacy.
        boolean migrated = tableExists("futures_usdt_cutover")
                && sql.queryForObject("SELECT COUNT(*) FROM futures_usdt_cutover WHERE id=1", Integer.class) == 1;
        if (activate != migrated) throw new IllegalStateException("tm.futures.shared-usdt must match the database cutover marker");
        if (!migrated) {
            if ((tableExists("member_futures_usdt") && sql.queryForObject("SELECT EXISTS(SELECT 1 FROM member_futures_usdt)", Integer.class) == 1)
                    || (tableExists("futures_usdt_cutover_preimage") && sql.queryForObject("SELECT EXISTS(SELECT 1 FROM futures_usdt_cutover_preimage)", Integer.class) == 1)) {
                throw new IllegalStateException("USDT Futures cutover: pooled data without an active marker");
            }
            return;
        }
        List<Long> ids = sql.queryForObject("SELECT btc_id,eth_id,ltc_id,sol_id FROM futures_usdt_cutover WHERE id=1",
                (rs, row) -> Arrays.asList(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
        List<Long> listed = sql.queryForList("SELECT id FROM contract_coin WHERE BINARY symbol IN (?,?,?,?) AND type=0 AND BINARY base_symbol='USDT' "
                + "AND trading_hours IS NULL AND swap_long IS NULL AND swap_short IS NULL ORDER BY BINARY symbol", Long.class, SYMBOLS.toArray());
        Integer aliases = sql.queryForObject("SELECT COUNT(*) FROM contract_coin WHERE symbol IN (?,?,?,?)", Integer.class, SYMBOLS.toArray());
        if (!ids.equals(listed) || aliases != SYMBOLS.size()) {
            throw new IllegalStateException("USDT Futures cutover: contract catalogue differs from recorded IDs");
        }
        Integer transactionalTables = sql.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND engine='InnoDB' "
                + "AND table_name IN ('member_futures_usdt','member_wallet','wallet_trans_record','member_transaction','contract_coin','contract_order_entrust','member_contract_wallet')", Integer.class);
        if (transactionalTables != 7) throw new IllegalStateException("USDT Futures cutover: all settlement tables must use InnoDB");
        Integer missing = sql.queryForObject("SELECT COUNT(*) FROM futures_usdt_cutover_preimage e JOIN member m ON m.id=e.member_id "
                + "LEFT JOIN member_futures_usdt p ON p.member_id=e.member_id WHERE p.member_id IS NULL", Integer.class);
        if (missing != 0) throw new IllegalStateException("USDT Futures cutover: missing migrated account cash row");
        // Refuse to start after a legacy writer has credited a migrated pair.
        Integer legacyCash = sql.queryForObject("SELECT COUNT(*) FROM member_contract_wallet WHERE contract_id IN (?,?,?,?) "
                + "AND (usdt_balance IS NULL OR usdt_balance<>0 OR usdt_frozen_balance IS NULL OR usdt_frozen_balance<>0)", Integer.class, ids.toArray());
        if (legacyCash != 0) throw new IllegalStateException("USDT Futures cutover: legacy cash on pooled contracts");
        Integer settlementColumns = sql.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND extra='' AND ("
                + "(table_name='member_futures_usdt' AND column_name='cash_usdt' AND column_type='decimal(26,8)' AND is_nullable='NO') "
                + "OR (table_name='contract_order_entrust' AND column_name='profit_and_loss' AND column_type='decimal(26,8)') "
                + "OR (table_name='member_transaction' AND column_name='amount' AND column_type='decimal(34,16)'))", Integer.class);
        if (settlementColumns != 3) throw new IllegalStateException("USDT Futures cutover: settlement column definition mismatch");
        Integer spotScale = sql.queryForObject("SELECT COALESCE(MAX(numeric_scale),0) FROM information_schema.columns WHERE table_schema=DATABASE() "
                + "AND table_name='member_wallet' AND column_name='balance' AND column_type IN ('decimal(26,8)','decimal(26,16)') AND extra=''", Integer.class);
        if (spotScale != 8 && spotScale != 16) throw new IllegalStateException("USDT Futures cutover: unsupported Spot balance precision");
        spotMax = BigDecimal.TEN.pow(26 - spotScale).subtract(BigDecimal.ONE.movePointLeft(spotScale));
        eligible = Collections.unmodifiableSet(new HashSet<>(ids));
    }

    private boolean tableExists(String name) {
        return sql.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name=?", Integer.class, name) == 1;
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean isEnabled() { return !eligible.isEmpty(); }

    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean handles(ContractCoin coin) { return coin != null && eligible.contains(coin.getId()); }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public void applyPositionQuote(MemberContractWallet wallet) {
        ContractCoin coin = wallet.getContractCoin();
        ContractCoinMatch match = matches.getContractCoinMatch(coin.getSymbol());
        BigDecimal mark = match == null ? null : match.freshObservedMark(System.currentTimeMillis());
        coin.setCurrentPrice(positive(mark) ? mark : null);
        Side longSide = side(wallet, true), shortSide = side(wallet, false);
        BigDecimal longLots = longSide.held(), shortLots = shortSide.held();
        BigDecimal share = wallet.getUsdtShareNumber();
        BigDecimal pnl = null;
        if (longLots.signum() == 0 && shortLots.signum() == 0) pnl = ZERO;
        else if (positive(mark) && positive(share) && (longLots.signum() == 0 || positive(longSide.entry))
                && (shortLots.signum() == 0 || positive(shortSide.entry))) {
            BigDecimal longPnl = longLots.signum() == 0 ? ZERO : mark.subtract(longSide.entry).multiply(longLots);
            BigDecimal shortPnl = shortLots.signum() == 0 ? ZERO : shortSide.entry.subtract(mark).multiply(shortLots);
            pnl = money(longPnl.add(shortPnl).multiply(share));
        }
        wallet.setUsdtTotalProfitAndLoss(pnl);
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public boolean missingPositionWallets(List<MemberContractWallet> wallets) {
        return isEnabled() && wallets.stream().filter(wallet -> handles(wallet.getContractCoin())).count() < eligible.size();
    }

    public void ensurePositionWallets(long memberId) {
        State state = load(memberId);
        for (Long id : eligible) {
            if (!state.wallets.containsKey(id)) wallet(state, em.find(ContractCoin.class, id), true);
        }
    }

    /** All state changes lock this InnoDB account row before touching any position, order, or Spot row. */
    private State load(long memberId) {
        require(isEnabled() && memberId > 0, INVALID);
        // JDBC must use the same enlisted connection as JPA. Strict writes cannot silently truncate the ledger.
        require(TransactionSynchronizationManager.isActualTransactionActive() && sql.getDataSource() != null
                && TransactionSynchronizationManager.hasResource(sql.getDataSource()), "CONTRACT_ENGINE_ERROR");
        String mode = sql.queryForObject("SELECT @@SESSION.sql_mode", (rs, row) -> {
            require(!rs.getStatement().getConnection().getAutoCommit(), "CONTRACT_ENGINE_ERROR");
            return rs.getString(1);
        });
        List<String> modes = mode == null ? Collections.emptyList() : Arrays.asList(mode.split(","));
        require(modes.contains("STRICT_ALL_TABLES") || modes.contains("STRICT_TRANS_TABLES"), "CONTRACT_ENGINE_ERROR");
        require(sql.queryForObject("SELECT COUNT(*) FROM member WHERE id=?", Integer.class, memberId) == 1, "ACCOUNT_NOT_EXIST");
        sql.update("INSERT INTO member_futures_usdt(member_id,cash_usdt) VALUES (?,0) ON DUPLICATE KEY UPDATE cash_usdt=cash_usdt", memberId);
        BigDecimal cash = sql.queryForObject("SELECT cash_usdt FROM member_futures_usdt WHERE member_id=? FOR UPDATE", BigDecimal.class, memberId);
        // The caller may have loaded a wallet/order through OpenEntityManagerInView. Discard those pre-lock copies.
        em.clear();
        return new State(memberId, cash,
                em.createQuery("select w from MemberContractWallet w join fetch w.contractCoin c where w.memberId=:member and c.id in :ids order by c.id", MemberContractWallet.class)
                        .setParameter("member", memberId).setParameter("ids", eligible).getResultList(),
                em.createQuery("select o from ContractOrderEntrust o where o.memberId=:member and o.contractId in :ids and o.status=:status order by o.id", ContractOrderEntrust.class)
                        .setParameter("member", memberId).setParameter("ids", eligible).setParameter("status", ENTRUST_ING).getResultList());
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<Long> candidates(ContractCoin coin, long afterMember, int limit) {
        if (!handles(coin)) return Collections.emptyList();
        return sql.queryForList("(SELECT DISTINCT member_id FROM member_contract_wallet WHERE contract_id=? AND member_id>? AND "
                        + "(usdt_buy_position>0 OR usdt_frozen_buy_position>0 OR usdt_sell_position>0 OR usdt_frozen_sell_position>0) ORDER BY member_id LIMIT ?) "
                        + "UNION (SELECT DISTINCT member_id FROM contract_order_entrust WHERE contract_id=? AND status=0 AND member_id>? "
                        + "ORDER BY member_id LIMIT ?) ORDER BY member_id LIMIT ?",
                Long.class, coin.getId(), afterMember, limit, coin.getId(), afterMember, limit, limit);
    }

    public Map<String, Object> account(long memberId) {
        State state = load(memberId);
        BigDecimal reserved = ZERO;
        for (MemberContractWallet wall : state.wallets.values()) {
            reserved = reserved.add(wall.getUsdtBuyPrincipalAmount()).add(wall.getUsdtSellPrincipalAmount());
        }
        for (ContractOrderEntrust order : state.orders) reserved = reserved.add(held(order));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("balance", state.cash.max(ZERO));
        if (state.cash.signum() < 0) data.put("deficit", state.cash.negate());
        data.put("reserved", reserved);
        try {
            data.put("available", risk(state, new Marks()).available(state.cash));
        } catch (SwapFundsService.FundsException ex) {
            if (!STALE.equals(ex.getMessage())) throw ex;
            data.put("available", null);
        }
        return data;
    }

    public void transfer(long memberId, long spotWalletId, boolean toSwap, BigDecimal amount) {
        require(positive(amount) && amount.compareTo(TRANSFER_MAX) <= 0 && amount.stripTrailingZeros().scale() <= 8, INVALID);
        State state = load(memberId);
        if (toSwap) {
            require(sql.update("UPDATE member_wallet SET balance=balance-?,version=version+1" + SPOT_OWNER + " AND is_lock=0 AND balance>=?",
                    amount, spotWalletId, memberId, amount) == 1, "WALLET_NOT_AMOUNT_OUT");
            state.cash = state.cash.add(amount);
        } else {
            require(risk(state, new Marks()).available(state.cash).compareTo(amount) >= 0, "WALLET_NOT_AMOUNT_OUT");
            require(sql.update("UPDATE member_wallet SET balance=balance+?,version=version+1" + SPOT_OWNER + " AND balance<=?",
                    amount, spotWalletId, memberId, spotMax.subtract(amount)) == 1, "NO_IN_OUT_WALLET");
            state.cash = state.cash.subtract(amount);
        }
        WalletTransRecord record = new WalletTransRecord();
        record.setMemberId(memberId);
        record.setUnit("USDT");
        record.setAmount(amount);
        record.setSource(toSwap ? WalletType.SPOT : WalletType.SWAP);
        record.setTarget(toSwap ? WalletType.SWAP : WalletType.SPOT);
        saveCash(state);
        em.persist(record);
    }

    public ContractOrderEntrust place(ContractOrderEntrust order, ContractCoin requested, BigDecimal requestedLeverage) {
        require(handles(requested) && requested.getId().equals(order.getContractId()) && requested.getSymbol().equals(order.getSymbol())
                && order.getId() == null && (order.getEntrustType() == OPEN || order.getEntrustType() == CLOSE)
                && (order.getDirection() == BUY || order.getDirection() == SELL) && validLots(order.getVolume()), INVALID);
        State state = load(order.getMemberId());
        require(canTrade(state.member), "CANNOT_TRADE");
        MemberContractWallet wall = wallet(state, requested, order.getEntrustType() == OPEN);
        ContractCoin coin = wall.getContractCoin();
        Marks marks = new Marks();
        BigDecimal mark = marks.price(coin);
        require(priceValid(order.getEntrustPrice(), order.getType() != LIMIT_PRICE), INVALID);
        require(mark.compareTo(LEGACY_DECIMAL_MAX) <= 0, "CONTRACT_ENGINE_ERROR");
        require(order.getType() == MARKET_PRICE || order.getType() == LIMIT_PRICE || order.getType() == SPOT_LIMIT, INVALID);
        if (order.getType() == SPOT_LIMIT) require(priceValid(order.getTriggerPrice(), false) && order.getTriggerPrice().compareTo(mark) != 0, "TRIGGER_PRICE1");
        else order.setTriggerPrice(null);
        if (order.getType() == LIMIT_PRICE) {
            BigDecimal tolerance = new BigDecimal(order.getEntrustType() == OPEN ? "0.20" : "0.02");
            require(mark.subtract(order.getEntrustPrice()).abs().compareTo(mark.multiply(tolerance)) <= 0, "ORDER_PRICE_OVERRUN");
        }
        order.setCurrentPrice(mark);
        require(wall.getUsdtPattern() == FIXED || wall.getUsdtPattern() == CROSSED, "CONTRACT_ENGINE_ERROR");
        order.setPatterns(wall.getUsdtPattern());
        order.setShareNumber(coin.getShareNumber());
        order.setStatus(ENTRUST_ING);
        order.setPrincipalAmount(ZERO);
        order.setOpenFee(ZERO);
        order.setCloseFee(ZERO);
        if (order.getEntrustType() == OPEN) {
            requireOpen(coin, order);
            boolean buy = order.getDirection() == BUY;
            require(order.getVolume().compareTo(coin.getMinShare()) >= 0 && order.getVolume().compareTo(coin.getMaxShare()) <= 0, INVALID);
            require(validLeverage(coin, requestedLeverage), "CONTRACT_MULTIPLE_NOT_ALLOWED");
            if (side(wall, buy).held().signum() == 0 && !pending(state, coin)) {
                // Same one leverage setting for the pair. Never resize existing or pending collateral implicitly.
                if (flat(wall)) setLeverage(wall, requestedLeverage);
            }
            require(side(wall, buy).leverage.compareTo(requestedLeverage) == 0, "CONTRACT_MULTIPLE_NOT_ALLOWED");
            fundOpen(state, wall, order, marks, mark, order.getType() != SPOT_LIMIT);
        } else {
            Side side = side(wall, order.getDirection() == SELL);
            require(side.free.compareTo(order.getVolume()) >= 0, "WRONG_AMOUNT_COMMISSION");
            if (order.getType() != SPOT_LIMIT) lockClose(wall, order);
        }
        em.persist(order);
        saveCash(state);
        return order;
    }

    public void cancel(long memberId, long orderId) {
        State state = load(memberId);
        for (ContractOrderEntrust order : state.orders) {
            if (order.getId() == orderId) {
                release(state, order);
                saveCash(state);
                return;
            }
        }
        throw fail("DELEGATE_STATUS_ERROR");
    }

    public List<ContractOrderEntrust> closeAll(long memberId, ContractCoin coin, Integer type) {
        require(type != null && type >= 0 && type <= 2, INVALID);
        State state = load(memberId);
        require(canTrade(state.member), "CANNOT_TRADE");
        MemberContractWallet wall = wallet(state, coin, false);
        BigDecimal mark = new Marks().price(wall.getContractCoin());
        require((type == 1 || side(wall, true).locked.signum() == 0) && (type == 0 || side(wall, false).locked.signum() == 0),
                type == 0 ? "CANCEL_CLOSING_ORDERS1" : type == 1 ? "CANCEL_CLOSING_ORDERS2" : "CANCEL_CLOSING_ORDERS3");
        List<ContractOrderEntrust> orders = new ArrayList<>();
        for (boolean isLong : new boolean[]{true, false}) {
            if (type != 2 && isLong != (type == 0)) continue;
            Side side = side(wall, isLong);
            if (side.free.signum() == 0) continue;
            ContractOrderEntrust order = closeOrder(wall, isLong, side.free, mark, null);
            lockClose(wall, order);
            em.persist(order);
            orders.add(order);
        }
        require(!orders.isEmpty(), type == 0 ? "NO_LONG_ORDER" : type == 1 ? "NO_SHORT_ORDER" : "NO_LONG_SHORT_ORDERS");
        return orders;
    }

    public void changePattern(long memberId, ContractCoin coin, ContractOrderPattern target) {
        require(target == FIXED || target == CROSSED, INVALID);
        State state = load(memberId);
        MemberContractWallet wall = wallet(state, coin, true);
        require(flat(wall) && !pending(state, coin), "CANCEL_FIRST");
        wall.setUsdtPattern(target);
    }

    public void changeLeverage(long memberId, ContractCoin coin, BigDecimal leverage) {
        State state = load(memberId);
        MemberContractWallet wall = wallet(state, coin, true);
        require(validLeverage(wall.getContractCoin(), leverage), "CONTRACT_MULTIPLE_NOT_ALLOWED");
        require(flat(wall) && !pending(state, coin), "CANCEL_FIRST");
        setLeverage(wall, leverage);
    }

    public void changeMargin(long memberId, ContractCoin coin, ContractOrderDirection direction, Integer type, BigDecimal principal) {
        require((direction == BUY || direction == SELL) && type != null && (type == 0 || type == 1)
                && positive(principal) && principal.stripTrailingZeros().scale() <= 8, INVALID);
        State state = load(memberId);
        MemberContractWallet wall = wallet(state, coin, false);
        require(wall.getUsdtPattern() == FIXED, "FULL_WAREHOUSE_MODE");
        boolean isLong = direction == BUY;
        Side side = side(wall, isLong);
        require(side.held().signum() > 0, "TPSL_NO_POSITION");
        Marks marks = new Marks();
        BigDecimal mark = marks.price(wall.getContractCoin());
        if (type == 0) {
            require(risk(state, marks).available(state.cash).compareTo(principal) >= 0, FUNDS);
            BigDecimal next = side.principal.add(principal);
            require(next.compareTo(LEGACY_DECIMAL_MAX) <= 0, INVALID);
            setPrincipal(wall, isLong, next);
            state.cash = state.cash.subtract(principal);
        } else {
            BigDecimal next = side.principal.subtract(principal);
            require(next.signum() > 0, "INSUFFICIENT_MARGIN_UNABLE_ADJUST");
            setPrincipal(wall, isLong, next);
            require(!isolatedAtRisk(wall, isLong, mark), "INSUFFICIENT_MARGIN_UNABLE_ADJUST");
            require(!positive(side.sl) || !isolatedAtRisk(wall, isLong, side.sl), Tpsl.SL_LIQ);
            state.cash = state.cash.add(principal);
        }
        saveCash(state);
    }

    public void setProtection(long memberId, ContractCoin coin, ContractOrderDirection direction, BigDecimal tp, BigDecimal sl) {
        require(direction == BUY || direction == SELL, INVALID);
        State state = load(memberId);
        MemberContractWallet wall = wallet(state, coin, false);
        Marks marks = new Marks();
        boolean isLong = direction == BUY;
        Side side = side(wall, isLong);
        require(side.held().signum() > 0, "TPSL_NO_POSITION");
        validateProtection(state, wall, wall, isLong, tp, sl, marks.price(wall.getContractCoin()), marks, state.cash);
        setLevels(wall, isLong, positive(tp) ? tp : null, positive(sl) ? sl : null);
    }

    /** A feed/Kafka message is a wake-up only; it cannot authorize a fill or a liquidation. */
    public void advance(long memberId, ContractCoin coin) {
        if (!handles(coin)) return;
        State state = load(memberId);
        MemberContractWallet wall = state.wallets.get(coin.getId());
        if (wall == null) return;
        Marks marks = new Marks();
        BigDecimal mark = marks.maybe(wall.getContractCoin());
        if (mark == null) return;
        boolean allCrossMarks = true;
        Risk cross = null;
        try {
            cross = risk(state, marks);
        } catch (SwapFundsService.FundsException ex) {
            if (!STALE.equals(ex.getMessage())) throw ex;
            allCrossMarks = false;
        }
        if (cross != null) protectCross(state, marks, cross);
        if (wall.getUsdtPattern() == FIXED) {
            for (boolean isLong : new boolean[]{true, false}) {
                if (isolatedAtRisk(wall, isLong, mark)) liquidateSide(state, wall, isLong, mark);
            }
        }
        for (boolean isLong : new boolean[]{true, false}) {
            Side side = side(wall, isLong);
            BigDecimal level = Tpsl.firedLevel(isLong, side.tp, side.sl, mark);
            if (level != null && side.held().signum() > 0) {
                // Whole-side protection takes precedence over resting close orders.
                cancelSideCloses(state, wall, isLong, null);
                ContractOrderEntrust order = closeOrder(wall, isLong, side(wall, isLong).free, mark, level);
                lockClose(wall, order);
                setLevels(wall, isLong, null, null);
                em.persist(order);
                fillClose(state, wall, order, exitPrice(wall.getContractCoin(), isLong, mark), false);
            }
        }
        // Close before open. Mark and wallet snapshots are taken after the member lock, not from the queue message.
        for (ContractOrderEntrust order : state.orders) {
            if (!order.getContractId().equals(coin.getId()) || order.getStatus() != ENTRUST_ING || order.getEntrustType() != CLOSE) continue;
            if (order.getType() == SPOT_LIMIT) {
                if (!triggered(order, mark) || side(wall, order.getDirection() == SELL).free.compareTo(order.getVolume()) < 0) continue;
                activate(order);
                lockClose(wall, order);
            }
            BigDecimal execution = execution(wall.getContractCoin(), order, mark, true);
            if (execution != null) fillClose(state, wall, order, execution, false);
        }
        if (allCrossMarks) {
            // Exiting a hedge can worsen account risk; do not wait for the next feed update.
            protectCross(state, marks, risk(state, marks));
            for (ContractOrderEntrust order : state.orders) {
                if (!order.getContractId().equals(coin.getId()) || order.getStatus() != ENTRUST_ING || order.getEntrustType() != OPEN) continue;
                advanceOpen(state, wall, order, marks, mark);
            }
        }
        saveCash(state);
        flushTotals(state);
    }

    private void advanceOpen(State state, MemberContractWallet wall, ContractOrderEntrust order, Marks marks, BigDecimal mark) {
        ContractCoin coin = wall.getContractCoin();
        if (coin.getEnable() != 1 || coin.getExchangeable() != 1 || !canTrade(state.member)) { release(state, order); return; }
        if (order.getType() == SPOT_LIMIT) {
            if (!triggered(order, mark)) return;
            try {
                requireOpen(coin, order);
                fundOpen(state, wall, order, marks, mark, true);
            } catch (SwapFundsService.FundsException ex) {
                if (!(FUNDS.equals(ex.getMessage()) || STALE.equals(ex.getMessage()))) order.setStatus(ENTRUST_FAILURE);
                return;
            }
            activate(order);
        }
        BigDecimal price = execution(coin, order, mark, true);
        if (price == null) return;
        BigDecimal held = held(order);
        try {
            requireOpen(coin, order);
            require(order.getPatterns() == wall.getUsdtPattern(), "CONTRACT_ENGINE_ERROR");
            validateShare(wall, coin);
            boolean buy = order.getDirection() == BUY;
            BigDecimal nextMargin = margin(order, coin, mark.max(price), side(wall, buy).leverage);
            BigDecimal fee = money(nextMargin.multiply(coin.getOpenFee()));
            BigDecimal unheld = state.cash.add(held);
            require(risk(state, marks).available(unheld).compareTo(nextMargin.add(fee)) >= 0, FUNDS);
            MemberContractWallet projected = projectOpen(wall, coin, buy, order.getVolume(), price, nextMargin, fee);
            validateOpenProtection(state, wall, projected, order, buy, mark, marks, unheld);
            require(projected.getUsdtPattern() != FIXED || !isolatedAtRisk(projected, buy, mark), FUNDS);
            require(!risk(state, marks, projected, null).breached(unheld.subtract(nextMargin).subtract(fee)), FUNDS);
            state.cash = unheld.subtract(nextMargin).subtract(fee);
            copyOpenedSide(wall, projected, buy);
            if (positive(order.getTpPrice())) setTp(wall, buy, order.getTpPrice());
            if (positive(order.getSlPrice())) setSl(wall, buy, order.getSlPrice());
            order.setPrincipalAmount(nextMargin);
            order.setOpenFee(fee);
            filled(order, price, ZERO);
            ledger(state.member, order, fee.negate(), TransactionType.CONTRACT_FEE);
            if (fee.signum() != 0) {
                Totals totals = state.totals(coin.getId());
                totals.openFee = totals.openFee.add(fee);
            }
        } catch (SwapFundsService.FundsException ex) {
            if (STALE.equals(ex.getMessage())) return;
            release(state, order);
            order.setStatus(ENTRUST_FAILURE);
        }
    }

    private void fundOpen(State state, MemberContractWallet wall, ContractOrderEntrust order, Marks marks, BigDecimal mark, boolean reserve) {
        ContractCoin coin = wall.getContractCoin();
        BigDecimal limit = order.getEntrustPrice();
        BigDecimal expected = (order.getType() != MARKET_PRICE && positive(limit)) ? limit : execution(coin, order, mark, false);
        if (order.getType() == SPOT_LIMIT && !positive(limit)) {
            expected = spreadPrice(coin, order.getDirection() == BUY, reserve ? mark : order.getTriggerPrice());
        }
        require(positive(expected), STALE);
        boolean buy = order.getDirection() == BUY;
        validateShare(wall, coin);
        BigDecimal principal = margin(order, coin, mark.max(expected), side(wall, buy).leverage);
        BigDecimal fee = money(principal.multiply(coin.getOpenFee()));
        BigDecimal debit = principal.add(fee);
        require(risk(state, marks).available(state.cash).compareTo(debit) >= 0, FUNDS);
        MemberContractWallet projected = projectOpen(wall, coin, buy, order.getVolume(), expected, principal, fee);
        validateOpenProtection(state, wall, projected, order, buy,
                order.getType() == MARKET_PRICE || (order.getType() == SPOT_LIMIT && reserve && !positive(limit)) ? mark : null, marks, state.cash);
        BigDecimal scenario = order.getType() == MARKET_PRICE ? mark : order.getType() == SPOT_LIMIT && !reserve ? order.getTriggerPrice() : positive(limit) ? limit : mark;
        require(projected.getUsdtPattern() != FIXED || !isolatedAtRisk(projected, buy, scenario), FUNDS);
        require(!risk(state, marks, projected, scenario).breached(state.cash.subtract(debit)), FUNDS);
        if (reserve) {
            order.setPrincipalAmount(principal);
            order.setOpenFee(fee);
            state.cash = state.cash.subtract(debit);
        }
    }

    private void protectCross(State state, Marks marks, Risk cross) {
        if (!cross.breached(state.cash)) return;
        for (ContractOrderEntrust order : state.orders) {
            if (order.getStatus() == ENTRUST_ING && order.getPatterns() == CROSSED && order.getEntrustType() == OPEN) release(state, order);
        }
        if (cross.breached(state.cash)) liquidateCross(state, marks);
    }

    private void liquidateCross(State state, Marks marks) {
        for (ContractOrderEntrust order : state.orders) {
            if (order.getStatus() == ENTRUST_ING && order.getPatterns() == CROSSED) release(state, order);
        }
        for (MemberContractWallet wall : state.wallets.values()) {
            if (wall.getUsdtPattern() != CROSSED || flat(wall)) continue;
            BigDecimal mark = marks.price(wall.getContractCoin());
            for (boolean isLong : new boolean[]{true, false}) liquidateSide(state, wall, isLong, mark);
        }
        capCashLoss(state);
    }

    private void liquidateSide(State state, MemberContractWallet wall, boolean isLong, BigDecimal mark) {
        if (side(wall, isLong).held().signum() == 0) return;
        for (ContractOrderEntrust order : state.orders) {
            if (order.getStatus() == ENTRUST_ING && order.getContractId().equals(wall.getContractCoin().getId())
                    && (isLong == (order.getEntrustType() == OPEN ? order.getDirection() == BUY : order.getDirection() == SELL))) release(state, order);
        }
        Side side = side(wall, isLong);
        require(side.locked.signum() == 0 && side.free.signum() > 0, "CONTRACT_ENGINE_ERROR");
        ContractOrderEntrust order = closeOrder(wall, isLong, side.free, mark, null);
        order.setIsBlast(1);
        lockClose(wall, order);
        em.persist(order);
        fillClose(state, wall, order, exitPrice(wall.getContractCoin(), isLong, mark), wall.getUsdtPattern() == CROSSED);
    }

    private void fillClose(State state, MemberContractWallet wall, ContractOrderEntrust order, BigDecimal price, boolean crossBatch) {
        if (price == null) throw fail("CONTRACT_ENGINE_ERROR");
        boolean isLong = order.getDirection() == SELL;
        Side side = side(wall, isLong);
        BigDecimal qty = order.getVolume();
        require(qty.signum() > 0 && side.locked.compareTo(qty) >= 0 && positive(side.entry), "CONTRACT_ENGINE_ERROR");
        BigDecimal released = side.principal.multiply(qty).divide(side.held(), 8, RoundingMode.DOWN);
        BigDecimal pnl = money((isLong ? price.subtract(side.entry) : side.entry.subtract(price)).multiply(qty).multiply(wall.getUsdtShareNumber()));
        BigDecimal fee = money(released.multiply(wall.getContractCoin().getCloseFee()));
        BigDecimal settlement = released.add(pnl).subtract(fee);
        if (wall.getUsdtPattern() == FIXED && settlement.signum() < 0) {
            // Limited to the isolated allocation. Record the realized loss the wallet actually bore.
            fee = fee.min(released);
            pnl = fee.subtract(released);
            settlement = ZERO;
        }
        state.cash = state.cash.add(settlement);
        setQuantity(wall, isLong, side.free, side.locked.subtract(qty));
        setPrincipal(wall, isLong, side.principal.subtract(released));
        if (side.held().compareTo(qty) == 0) {
            setEntry(wall, isLong, ZERO);
            setLevels(wall, isLong, null, null);
            cancelSideCloses(state, wall, isLong, order);
        }
        order.setPrincipalAmount(released);
        order.setCloseFee(fee);
        filled(order, price, pnl);
        ledger(state.member, order, fee.negate(), TransactionType.CONTRACT_FEE);
        ledger(state.member, order, pnl, pnl.signum() < 0 ? TransactionType.CONTRACT_LOSS : TransactionType.CONTRACT_PROFIT);
        // ponytail: informational legacy counters saturate; exact history is the settlement ledger.
        if (pnl.signum() < 0) wall.setUsdtLoss(nvl(wall.getUsdtLoss()).subtract(pnl).min(LEGACY_DECIMAL_MAX));
        else wall.setUsdtProfit(nvl(wall.getUsdtProfit()).add(pnl).min(LEGACY_DECIMAL_MAX));
        if (fee.signum() != 0 || pnl.signum() != 0) {
            Totals totals = state.totals(wall.getContractCoin().getId());
            totals.closeFee = totals.closeFee.add(fee);
            if (pnl.signum() < 0) totals.profit = totals.profit.subtract(pnl);
            else totals.loss = totals.loss.add(pnl);
        }
        // A close can settle through a gap. Retain deficit against other cross principal; never debit Spot or isolated.
        if (!crossBatch && !hasCross(state)) capCashLoss(state);
    }

    private void capCashLoss(State state) {
        if (state.cash.signum() < 0) {
            ledger(state.member, null, state.cash.negate(), TransactionType.CONTRACT_PROFIT);
            state.cash = ZERO;
        }
    }

    private void cancelSideCloses(State state, MemberContractWallet wall, boolean isLong, ContractOrderEntrust filled) {
        for (ContractOrderEntrust pending : state.orders) {
            if (pending != filled && pending.getContractId().equals(wall.getContractCoin().getId())
                    && pending.getEntrustType() == CLOSE && ((pending.getDirection() == SELL) == isLong)) release(state, pending);
        }
    }

    private void release(State state, ContractOrderEntrust order) {
        if (order.getStatus() != ENTRUST_ING) return;
        if (order.getEntrustType() == OPEN) state.cash = state.cash.add(held(order));
        else if (order.getType() != SPOT_LIMIT) {
            MemberContractWallet wall = state.wallets.get(order.getContractId());
            require(wall != null, "CONTRACT_ENGINE_ERROR");
            boolean isLong = order.getDirection() == SELL;
            Side side = side(wall, isLong);
            require(side.locked.compareTo(order.getVolume()) >= 0, "CONTRACT_ENGINE_ERROR");
            setQuantity(wall, isLong, side.free.add(order.getVolume()), side.locked.subtract(order.getVolume()));
        }
        order.setStatus(ENTRUST_CANCEL);
    }

    private void validateOpenProtection(State state, MemberContractWallet wall, MemberContractWallet projected,
                                        ContractOrderEntrust order, boolean isLong, BigDecimal current, Marks marks, BigDecimal cashBefore) {
        Side existing = side(wall, isLong);
        BigDecimal tp = order.getTpPrice(), sl = order.getSlPrice();
        require((tp == null || priceValid(tp, true)) && (sl == null || priceValid(sl, true)), INVALID);
        validateProtection(state, wall, projected, isLong, positive(tp) ? tp : existing.tp,
                positive(sl) ? sl : existing.sl, current, marks, cashBefore);
    }

    private void validateProtection(State state, MemberContractWallet wall, MemberContractWallet projected, boolean isLong,
                                    BigDecimal tp, BigDecimal sl, BigDecimal current, Marks marks, BigDecimal cashBefore) {
        require((tp == null || priceValid(tp, true)) && (sl == null || priceValid(sl, true)), INVALID);
        String sideError = Tpsl.validate(isLong, side(projected, isLong).entry, tp, sl);
        require(sideError == null, sideError);
        require(Tpsl.firedLevel(isLong, tp, sl, current) == null, "TPSL_CROSSED");
        if (!positive(sl)) return;
        if (projected.getUsdtPattern() == FIXED) require(!isolatedAtRisk(projected, isLong, sl), Tpsl.SL_LIQ);
        else {
            BigDecimal extra = side(projected, isLong).principal.subtract(side(wall, isLong).principal);
            BigDecimal fee = money(extra.multiply(wall.getContractCoin().getOpenFee()));
            require(!risk(state, marks, projected, sl).breached(cashBefore.subtract(extra).subtract(fee)), Tpsl.SL_LIQ);
        }
    }

    private Risk risk(State state, Marks marks) { return risk(state, marks, null, null); }

    private Risk risk(State state, Marks marks, MemberContractWallet projected, BigDecimal scenarioMark) {
        Risk result = new Risk();
        for (MemberContractWallet row : state.wallets.values()) {
            boolean replace = projected != null && projected.getId().equals(row.getId());
            MemberContractWallet wall = replace ? projected : row;
            if (wall.getUsdtPattern() != CROSSED || flat(wall)) continue;
            result.include(wall, replace && scenarioMark != null ? scenarioMark : marks.price(wall.getContractCoin()));
        }
        return result;
    }

    private static final class Risk {
        BigDecimal principal = ZERO, pnl = ZERO, maintenance = ZERO;
        boolean exposed;

        void include(MemberContractWallet wall, BigDecimal mark) {
            ContractCoin coin = wall.getContractCoin();
            for (boolean isLong : new boolean[]{true, false}) {
                Side side = side(wall, isLong);
                if (side.held().signum() == 0) continue;
                require(positive(side.entry) && positive(wall.getUsdtShareNumber()) && side.principal.signum() >= 0, "CONTRACT_ENGINE_ERROR");
                BigDecimal size = side.held().multiply(wall.getUsdtShareNumber());
                BigDecimal notional = size.multiply(mark);
                BigDecimal exit = exitPrice(coin, isLong, mark);
                pnl = pnl.add(size.multiply(isLong ? mark.subtract(side.entry) : side.entry.subtract(mark)));
                principal = principal.add(side.principal);
                maintenance = maintenance.add(notional.multiply(coin.getMaintenanceMarginRate()))
                        .add(side.principal.multiply(coin.getCloseFee())).add(size.multiply(exit.subtract(mark).abs()));
                exposed = true;
            }
        }

        boolean breached(BigDecimal cash) { return exposed && cash.add(principal).add(pnl).compareTo(maintenance) <= 0; }
        BigDecimal available(BigDecimal cash) {
            if (!exposed) return cash.max(ZERO);
            // Don't spend unrealized wins. Keep a positive unit of headroom above the liquidation boundary.
            return cash.min(cash.add(principal).add(pnl.min(ZERO)).subtract(maintenance).subtract(USDT_STEP))
                    .max(ZERO).setScale(8, RoundingMode.DOWN);
        }
    }

    private final class Marks {
        final long asOf = System.currentTimeMillis();
        final Map<Long, BigDecimal> prices = new HashMap<>();
        BigDecimal maybe(ContractCoin coin) {
            if (!prices.containsKey(coin.getId())) {
                ContractCoinMatch match = matches.getContractCoinMatch(coin.getSymbol());
                prices.put(coin.getId(), match == null ? null : match.freshObservedMark(asOf));
            }
            return prices.get(coin.getId());
        }
        BigDecimal price(ContractCoin coin) {
            BigDecimal mark = maybe(coin);
            require(positive(mark), STALE);
            return mark;
        }
    }

    private static final class Totals {
        BigDecimal openFee = ZERO, closeFee = ZERO, profit = ZERO, loss = ZERO;
    }

    private static final class State {
        final long member;
        final Map<Long, MemberContractWallet> wallets = new LinkedHashMap<>();
        final SortedMap<Long, Totals> totals = new TreeMap<>();
        Totals totals(long contract) { return totals.computeIfAbsent(contract, id -> new Totals()); }
        final List<ContractOrderEntrust> orders;
        final BigDecimal before;
        BigDecimal cash;
        State(long member, BigDecimal cash, List<MemberContractWallet> wallets, List<ContractOrderEntrust> orders) {
            this.member = member;
            this.cash = this.before = cash;
            this.orders = orders;
            for (MemberContractWallet wall : wallets) this.wallets.put(wall.getContractCoin().getId(), wall);
        }
    }

    private MemberContractWallet wallet(State state, ContractCoin coin, boolean create) {
        require(handles(coin), INVALID);
        MemberContractWallet wall = state.wallets.get(coin.getId());
        if (wall == null && create) {
            wall = MemberConsumer.newWallet(state.member, em.find(ContractCoin.class, coin.getId()));
            em.persist(wall);
            state.wallets.put(coin.getId(), wall);
        }
        require(wall != null, "CONTRACT_ACCOUNT_NOT_EXIST");
        return wall;
    }

    private void saveCash(State state) {
        if (state.cash.compareTo(state.before) == 0) return;
        require(state.cash.abs().compareTo(POOL_MAX) <= 0, "CONTRACT_ENGINE_ERROR");
        require(sql.update("UPDATE member_futures_usdt SET cash_usdt=? WHERE member_id=?", state.cash, state.member) == 1, "CONTRACT_ENGINE_ERROR");
    }

    private void ledger(long member, ContractOrderEntrust order, BigDecimal amount, TransactionType type) {
        if (amount.signum() == 0) return;
        MemberTransaction line = new MemberTransaction();
        line.setMemberId(member);
        line.setAmount(amount);
        line.setSymbol("USDT");
        line.setType(type);
        line.setAddress(order == null ? "FUTURES_INSURANCE" : order.getContractOrderEntrustId());
        line.setCreateTime(DateUtil.getCurrentDate());
        line.setRealFee("0");
        line.setDiscountFee("0");
        em.persist(line);
    }

    private void flushTotals(State state) {
        // Different members can close different legs in one advance. Lock shared reporting rows in one ID order.
        state.totals.forEach((id, t) -> sql.update("UPDATE contract_coin SET "
                        + "total_open_fee=LEAST(?,COALESCE(total_open_fee,0)+?),total_close_fee=LEAST(?,COALESCE(total_close_fee,0)+?),"
                        + "total_profit=LEAST(?,COALESCE(total_profit,0)+?),total_loss=LEAST(?,COALESCE(total_loss,0)+?) WHERE id=?",
                POOL_MAX, t.openFee, POOL_MAX, t.closeFee, POOL_MAX, t.profit, POOL_MAX, t.loss, id));
    }

    private boolean canTrade(long memberId) {
        return sql.queryForObject("SELECT COUNT(*) FROM member WHERE id=? AND transaction_status=?", Integer.class,
                memberId, BooleanEnum.IS_TRUE.ordinal()) == 1;
    }

    private static void requireOpen(ContractCoin coin, ContractOrderEntrust order) {
        boolean buy = order.getDirection() == BUY;
        require(coin.getEnable() == 1 && coin.getExchangeable() == 1, "COIN_FORBIDDEN");
        require((buy ? coin.getEnableOpenBuy() : coin.getEnableOpenSell()) == BooleanEnum.IS_TRUE, buy ? "SUSPEND_LONG1" : "SUSPEND_SHORT1");
        if (order.getType() == MARKET_PRICE || (order.getType() == SPOT_LIMIT && !positive(order.getEntrustPrice()))) {
            require((buy ? coin.getEnableMarketBuy() : coin.getEnableMarketSell()) == BooleanEnum.IS_TRUE, buy ? "SUSPEND_LONG2" : "SUSPEND_SHORT2");
        }
        if (order.getType() == SPOT_LIMIT) require(coin.getEnableTriggerEntrust() == BooleanEnum.IS_TRUE, "COIN_FORBIDDEN");
    }

    private static void validateShare(MemberContractWallet wallet, ContractCoin coin) {
        require(positive(coin.getShareNumber()) && (flat(wallet) || wallet.getUsdtShareNumber().compareTo(coin.getShareNumber()) == 0), "CONTRACT_ENGINE_ERROR");
    }

    private static BigDecimal margin(ContractOrderEntrust order, ContractCoin coin, BigDecimal mark, BigDecimal leverage) {
        require(positive(leverage) && positive(coin.getShareNumber()), INVALID);
        BigDecimal principal = order.getVolume().multiply(coin.getShareNumber()).multiply(mark).divide(leverage, 4, RoundingMode.DOWN);
        require(positive(principal), FUNDS);
        return principal;
    }

    private static BigDecimal execution(ContractCoin coin, ContractOrderEntrust order, BigDecimal mark, boolean limit) {
        boolean buy = order.getDirection() == BUY;
        BigDecimal price = order.getEntrustType() == CLOSE ? exitPrice(coin, !buy, mark) : spreadPrice(coin, buy, mark);
        if (!positive(price)) return null;
        if (limit && order.getType() == LIMIT_PRICE && (buy ? price.compareTo(order.getEntrustPrice()) > 0 : price.compareTo(order.getEntrustPrice()) < 0)) return null;
        return price;
    }

    private static BigDecimal exitPrice(ContractCoin coin, boolean isLong, BigDecimal mark) {
        return spreadPrice(coin, !isLong, mark).max(USDT_STEP);
    }

    private static BigDecimal spreadPrice(ContractCoin coin, boolean buy, BigDecimal mark) {
        BigDecimal spread = nvl(coin.getSpread()).max(ZERO);
        BigDecimal shift = Integer.valueOf(1).equals(coin.getSpreadType()) ? mark.multiply(spread) : spread;
        return money(buy ? mark.add(shift) : mark.subtract(shift));
    }

    private static boolean triggered(ContractOrderEntrust order, BigDecimal mark) {
        BigDecimal trigger = order.getTriggerPrice();
        if (!positive(trigger) || !positive(order.getCurrentPrice())) return false;
        return trigger.compareTo(order.getCurrentPrice()) > 0 ? mark.compareTo(trigger) >= 0 : mark.compareTo(trigger) <= 0;
    }

    private static void activate(ContractOrderEntrust order) {
        order.setType(positive(order.getEntrustPrice()) ? LIMIT_PRICE : MARKET_PRICE);
        order.setTriggeringTime(System.currentTimeMillis());
    }

    private static BigDecimal held(ContractOrderEntrust order) {
        return order.getEntrustType() == OPEN && order.getType() != SPOT_LIMIT ? order.getPrincipalAmount().add(order.getOpenFee()) : ZERO;
    }

    private static boolean pending(State state, ContractCoin coin) {
        return state.orders.stream().anyMatch(o -> o.getContractId().equals(coin.getId()) && o.getStatus() == ENTRUST_ING);
    }

    private static boolean hasCross(State state) {
        return state.wallets.values().stream().anyMatch(w -> w.getUsdtPattern() == CROSSED && !flat(w));
    }

    private static boolean flat(MemberContractWallet wall) { return side(wall, true).held().signum() == 0 && side(wall, false).held().signum() == 0; }

    private static boolean isolatedAtRisk(MemberContractWallet wall, boolean isLong, BigDecimal mark) {
        Side side = side(wall, isLong);
        if (side.held().signum() == 0) return false;
        ContractCoin coin = wall.getContractCoin();
        require(positive(wall.getUsdtShareNumber()) && positive(side.entry), "CONTRACT_ENGINE_ERROR");
        BigDecimal size = side.held().multiply(wall.getUsdtShareNumber());
        BigDecimal exit = exitPrice(coin, isLong, mark);
        BigDecimal equity = side.principal.add(size.multiply(isLong ? exit.subtract(side.entry) : side.entry.subtract(exit)));
        BigDecimal need = size.multiply(mark).multiply(coin.getMaintenanceMarginRate()).add(side.principal.multiply(coin.getCloseFee()));
        return equity.compareTo(need) <= 0;
    }

    private static ContractOrderEntrust closeOrder(MemberContractWallet wall, boolean isLong, BigDecimal quantity, BigDecimal mark, BigDecimal level) {
        ContractCoin coin = wall.getContractCoin();
        ContractOrderEntrust order = new ContractOrderEntrust();
        order.setContractId(coin.getId());
        order.setMemberId(wall.getMemberId());
        order.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        order.setSymbol(coin.getSymbol());
        order.setBaseSymbol("USDT");
        order.setCoinSymbol(coin.getCoinSymbol());
        order.setPrincipalUnit("USDT");
        order.setVolume(quantity);
        order.setDirection(isLong ? SELL : BUY);
        order.setPatterns(wall.getUsdtPattern());
        order.setType(MARKET_PRICE);
        order.setEntrustType(CLOSE);
        order.setStatus(ENTRUST_ING);
        order.setCurrentPrice(mark);
        order.setEntrustPrice(ZERO);
        order.setTriggerPrice(level == null ? ZERO : level);
        order.setTriggeringTime(level == null ? 0L : System.currentTimeMillis());
        order.setCreateTime(System.currentTimeMillis());
        order.setTradedPrice(ZERO);
        order.setTradedVolume(ZERO);
        order.setProfitAndLoss(ZERO);
        order.setOpenFee(ZERO);
        order.setCloseFee(ZERO);
        order.setPrincipalAmount(ZERO);
        order.setShareNumber(wall.getUsdtShareNumber());
        return order;
    }

    private static void lockClose(MemberContractWallet wall, ContractOrderEntrust order) {
        boolean isLong = order.getDirection() == SELL;
        Side side = side(wall, isLong);
        require(positive(order.getVolume()) && side.free.compareTo(order.getVolume()) >= 0, "WRONG_AMOUNT_COMMISSION");
        setQuantity(wall, isLong, side.free.subtract(order.getVolume()), side.locked.add(order.getVolume()));
    }

    private static void filled(ContractOrderEntrust order, BigDecimal price, BigDecimal pnl) {
        order.setTradedPrice(price);
        order.setTradedVolume(order.getVolume());
        order.setProfitAndLoss(pnl);
        order.setStatus(ENTRUST_SUCCESS);
    }

    private static final class Side {
        final BigDecimal free, locked, entry, principal, leverage, tp, sl;
        Side(BigDecimal free, BigDecimal locked, BigDecimal entry, BigDecimal principal, BigDecimal leverage, BigDecimal tp, BigDecimal sl) {
            this.free = free; this.locked = locked; this.entry = entry; this.principal = principal; this.leverage = leverage; this.tp = tp; this.sl = sl;
        }
        BigDecimal held() { return free.add(locked); }
    }

    private static Side side(MemberContractWallet w, boolean isLong) {
        return isLong ? new Side(w.getUsdtBuyPosition(), w.getUsdtFrozenBuyPosition(), w.getUsdtBuyPrice(), w.getUsdtBuyPrincipalAmount(), w.getUsdtBuyLeverage(), w.getUsdtBuyTp(), w.getUsdtBuySl())
                : new Side(w.getUsdtSellPosition(), w.getUsdtFrozenSellPosition(), w.getUsdtSellPrice(), w.getUsdtSellPrincipalAmount(), w.getUsdtSellLeverage(), w.getUsdtSellTp(), w.getUsdtSellSl());
    }

    private static MemberContractWallet projectOpen(MemberContractWallet wall, ContractCoin coin, boolean isLong,
                                                    BigDecimal volume, BigDecimal price, BigDecimal principal, BigDecimal fee) {
        MemberContractWallet projected = Tpsl.afterOpen(wall, coin, isLong, volume, price, principal, fee);
        Side opened = side(projected, isLong);
        // Validate persisted widths before reserving cash and again before filling a pending order.
        require(opened.held().compareTo(LEGACY_DECIMAL_MAX) <= 0 && positive(opened.entry)
                && opened.entry.compareTo(LEGACY_DECIMAL_MAX) <= 0 && opened.principal.compareTo(LEGACY_DECIMAL_MAX) <= 0
                && fee.compareTo(LEGACY_DECIMAL_MAX) <= 0, INVALID);
        projected.setId(wall.getId());
        projected.setContractCoin(coin);
        return projected;
    }

    private static void copyOpenedSide(MemberContractWallet wall, MemberContractWallet projected, boolean isLong) {
        Side side = side(projected, isLong);
        setQuantity(wall, isLong, side.free, side.locked);
        setEntry(wall, isLong, side.entry);
        setPrincipal(wall, isLong, side.principal);
        wall.setUsdtShareNumber(projected.getUsdtShareNumber());
    }

    private static void setQuantity(MemberContractWallet wall, boolean isLong, BigDecimal free, BigDecimal locked) {
        if (isLong) { wall.setUsdtBuyPosition(free); wall.setUsdtFrozenBuyPosition(locked); }
        else { wall.setUsdtSellPosition(free); wall.setUsdtFrozenSellPosition(locked); }
    }
    private static void setEntry(MemberContractWallet wall, boolean isLong, BigDecimal value) {
        if (isLong) wall.setUsdtBuyPrice(value); else wall.setUsdtSellPrice(value);
    }
    private static void setPrincipal(MemberContractWallet wall, boolean isLong, BigDecimal value) {
        if (isLong) wall.setUsdtBuyPrincipalAmount(value); else wall.setUsdtSellPrincipalAmount(value);
    }
    private static void setTp(MemberContractWallet wall, boolean isLong, BigDecimal value) {
        if (isLong) wall.setUsdtBuyTp(value); else wall.setUsdtSellTp(value);
    }
    private static void setSl(MemberContractWallet wall, boolean isLong, BigDecimal value) {
        if (isLong) wall.setUsdtBuySl(value); else wall.setUsdtSellSl(value);
    }
    private static void setLevels(MemberContractWallet wall, boolean isLong, BigDecimal tp, BigDecimal sl) {
        setTp(wall, isLong, tp);
        setSl(wall, isLong, sl);
    }
    private static void setLeverage(MemberContractWallet wall, BigDecimal leverage) {
        wall.setUsdtBuyLeverage(leverage);
        wall.setUsdtSellLeverage(leverage);
    }
    private static boolean validLeverage(ContractCoin coin, BigDecimal leverage) {
        if (!validLots(leverage) || coin.getLeverage() == null) return false;
        String[] levels = coin.getLeverage().split(",");
        if (coin.getLeverageType() == 1) return Arrays.stream(levels).anyMatch(value -> new BigDecimal(value.trim()).compareTo(leverage) == 0);
        return levels.length == 2 && new BigDecimal(levels[0].trim()).compareTo(leverage) <= 0 && new BigDecimal(levels[1].trim()).compareTo(leverage) >= 0;
    }
    private static boolean validLots(BigDecimal value) {
        return positive(value) && value.stripTrailingZeros().scale() <= 0 && value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0;
    }
    private static boolean priceValid(BigDecimal value, boolean zeroAllowed) {
        return value != null && (zeroAllowed ? value.signum() >= 0 : value.signum() > 0)
                && value.precision() - value.scale() <= 16 && value.stripTrailingZeros().scale() <= 8;
    }
    private static boolean positive(BigDecimal value) { return value != null && value.signum() > 0; }
    private static BigDecimal nvl(BigDecimal value) { return value == null ? ZERO : value; }
    private static BigDecimal money(BigDecimal value) { return value.setScale(8, RoundingMode.HALF_UP); }
    private static void require(boolean condition, String key) { if (!condition) throw fail(key); }
    private static SwapFundsService.FundsException fail(String key) { return new SwapFundsService.FundsException(key); }
}

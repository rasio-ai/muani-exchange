package com.rasio.exchange.core.service;

import com.rasio.exchange.core.entity.ExchangeCoin;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderDetail;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.ExchangeOrderStatus;
import com.rasio.exchange.core.entity.ExchangeOrderType;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.QExchangeOrder;
import com.rasio.shared.dao.MemberWalletDao;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.Order;
import com.rasio.shared.entity.RewardPromotionSetting;
import com.rasio.shared.entity.RewardRecord;


import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.PromotionRewardType;
import com.rasio.shared.constant.RewardRecordType;
import com.rasio.shared.constant.TransactionType;
import com.rasio.exchange.core.dao.ExchangeOrderRepository;

import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.PageResult;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.RewardPromotionSettingService;
import com.rasio.shared.service.RewardRecordService;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.util.DateUtil;
import com.rasio.exchange.core.util.GeneratorUtil;
import com.rasio.shared.util.MessageResult;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;
import org.springframework.jdbc.core.JdbcTemplate;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

@Slf4j
@Service
public class ExchangeOrderService extends BaseService {

    @Autowired
    private ExchangeOrderRepository exchangeOrderRepository;
    @Autowired
    private MemberWalletService memberWalletService;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MemberWalletDao walletDao;
    @Autowired
    private ExchangeCoinService exchangeCoinService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private MemberTransactionService transactionService;
    @Autowired
    private RewardPromotionSettingService rewardPromotionSettingService;
    @Autowired
    private RewardRecordService rewardRecordService;
    @Autowired
    private ExchangeOrderDetailService exchangeOrderDetailService;
    @Value("${channel.enable:false}")
    private Boolean channelEnable;
    @Value("${channel.exchange-rate:0.00}")
    private BigDecimal channelExchangeRate;

    @Autowired
    private LocaleMessageSourceService msService;
    public Page<ExchangeOrder> findAll(Predicate predicate, Pageable pageable) {
        return exchangeOrderRepository.findAll(predicate, pageable);
    }


    /**
     * Tambahkan order
     *
     * @param memberId
     * @param order
     * @return
     */
    @Transactional
    public MessageResult addOrder(Long memberId, ExchangeOrder order) {
        order.setTime(Calendar.getInstance().getTimeInMillis());
        order.setStatus(ExchangeOrderStatus.TRADING);
        order.setTradedAmount(BigDecimal.ZERO);
        order.setOrderId(GeneratorUtil.getOrderId("E"));
        log.info("add order:{}", order);
        if (order.getDirection() == ExchangeOrderDirection.BUY) {
            MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(order.getBaseSymbol(), memberId);
            if(wallet.getIsLock().equals(BooleanEnum.IS_TRUE)){
                return MessageResult.error(500,msService.getMessage("WALLET_LOCKED"));
            }
            BigDecimal turnover;
            if (order.getType() == ExchangeOrderType.MARKET_PRICE) {
                turnover = order.getAmount();
            } else {
                turnover = order.getAmount().multiply(order.getPrice());
            }
            if (wallet.getBalance().compareTo(turnover) < 0) {
                return MessageResult.error(500, "" +
                        "" + order.getBaseSymbol());
            } else {
                MessageResult result = memberWalletService.freezeBalance(wallet, turnover);
                if (result.getCode() != 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_COIN") + order.getBaseSymbol());
                }
            }
        } else if (order.getDirection() == ExchangeOrderDirection.SELL) {
            MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(order.getCoinSymbol(), memberId);
            if(wallet.getIsLock().equals(BooleanEnum.IS_TRUE)){
                return MessageResult.error(500,msService.getMessage("WALLET_LOCKED"));
            }
            if (wallet.getBalance().compareTo(order.getAmount()) < 0) {
                return MessageResult.error(500, msService.getMessage("INSUFFICIENT_COIN") + order.getCoinSymbol());
            } else {
                MessageResult result = memberWalletService.freezeBalance(wallet, order.getAmount());
                if (result.getCode() != 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_COIN") + order.getCoinSymbol());
                }
            }
        }
        order = exchangeOrderRepository.saveAndFlush(order);
        if (order != null) {
            enqueue(order, "ADD");
            return MessageResult.success(msService.getMessage("EX_CORE_SUCCESS"));
        } else {
            return MessageResult.error(500, msService.getMessage("EX_CORE_ERROR"));
        }
    }

    /**
     * @param uid
     * @param pageNo
     * @param pageSize
     * @return
     */
    public Page<ExchangeOrder> findHistory(Long uid, String symbol, int pageNo, int pageSize) {
        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "time"));
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, true));
        specification.add(Restrictions.eq("memberId", uid, true));
        specification.add(Restrictions.ne("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.findAll(specification, pageRequest);
    }
    
    /**
     * Cari order yang dapat dihapus dan bertanggal sebelum waktu yang ditetapkan
     * @param beforeTime
     * @return
     */
    public List<ExchangeOrder> queryHistoryDelete(long beforeTime,int limit){
    	return exchangeOrderRepository.queryHistoryDeleteList(beforeTime,limit);
    }
    
    /**
     * Hapus order yang memenuhi syarat penghapusan
     * @param beforeTime
     * @return
     */
    public int deleteHistory(long beforeTime) {
    	return exchangeOrderRepository.deleteHistory(beforeTime);
    }
    
    /**
     * Riwayat order di halaman akun
     * @param uid
     * @param symbol
     * @param type
     * @param status
     * @param startTime
     * @param endTime
     * @param pageNo
     * @param pageSize
     * @return
     */
    public Page<ExchangeOrder> findPersonalHistory(Long uid, String symbol, ExchangeOrderType type, ExchangeOrderStatus status, String startTime, String endTime, ExchangeOrderDirection direction, int pageNo, int pageSize) {
        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "time"));
        PageRequest pageRequest = new PageRequest(pageNo - 1, pageSize, orders);
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        if(StringUtils.isNotEmpty(symbol)){
            specification.add(Restrictions.eq("symbol", symbol, true));
        }
        if(type!=null&&StringUtils.isNotEmpty(type.toString())){
            specification.add(Restrictions.eq("type", type, true));
        }
        if(direction!=null&&StringUtils.isNotEmpty(direction.toString())){
            specification.add(Restrictions.eq("direction", direction, true));
        }
        specification.add(Restrictions.eq("memberId", uid, true));
        if (StringUtils.isNotEmpty(startTime)&&StringUtils.isNotEmpty(endTime)) {
            specification.add(Restrictions.gte("time", Long.valueOf(startTime), true));
            specification.add(Restrictions.lte("time", Long.valueOf(endTime), true));
        }

        if (status == null) {
            specification.add(Restrictions.ne("status", ExchangeOrderStatus.TRADING, false));
        } else {
            specification.add(Restrictions.eq("status", status, true));
        }

        return exchangeOrderRepository.findAll(specification, pageRequest);
    }


    /**
     * Order aktif di halaman akun
     *
     * @param uid
     * @param symbol
     * @param type
     * @param startTime
     * @param endTime
     * @param pageNo
     * @param pageSize
     * @return
     */
    public Page<ExchangeOrder> findPersonalCurrent(Long uid, String symbol, ExchangeOrderType type, String startTime, String endTime, ExchangeOrderDirection direction, int pageNo, int pageSize) {
        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "time"));
        PageRequest pageRequest = new PageRequest(pageNo - 1, pageSize, orders);
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        if(StringUtils.isNotEmpty(symbol)){
            specification.add(Restrictions.eq("symbol", symbol, true));
        }
        if(type!=null&&StringUtils.isNotEmpty(type.toString())){
            specification.add(Restrictions.eq("type", type, true));
        }
        specification.add(Restrictions.eq("memberId", uid, false));
        if (StringUtils.isNotEmpty(startTime)&&StringUtils.isNotEmpty(endTime) ) {
            specification.add(Restrictions.gte("time", Long.valueOf(startTime), true));
            specification.add(Restrictions.lte("time", Long.valueOf(endTime), true));
        }
        if(direction!=null&&StringUtils.isNotEmpty(direction.toString())){
            specification.add(Restrictions.eq("direction", direction, true));
        }
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.findAll(specification, pageRequest);
    }

    /**
     * Cari order yang sedang diperdagangkan
     *
     * @param uid
     * @param pageNo
     * @param pageSize
     * @return
     */
    public Page<ExchangeOrder> findCurrent(Long uid, String symbol, int pageNo, int pageSize) {
        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "time"));
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, true));
        specification.add(Restrictions.eq("memberId", uid, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.findAll(specification, pageRequest);
    }


    /** Pengakuan fill, saldo kedua pihak, dan jurnal aset dikomit bersama. */
    @Transactional
    public boolean processExchangeTrade(ExchangeTrade trade, boolean secondReferrerAward) {
        if (trade == null || trade.getTradeId() == null || !trade.getTradeId().matches("[A-Za-z0-9_-]{1,100}")
                || trade.getBuyOrderId() == null || trade.getSellOrderId() == null
                || trade.getBuyOrderId().equals(trade.getSellOrderId()) || trade.getTime() == null
                || !positive(trade.getAmount()) || !positive(trade.getPrice())
                || !positive(trade.getBuyTurnover()) || !positive(trade.getSellTurnover())) {
            throw new IllegalStateException("Fill Spot tidak valid");
        }
        boolean buyFirst = trade.getBuyOrderId().compareTo(trade.getSellOrderId()) < 0;
        ExchangeOrder first = lockOrder(buyFirst ? trade.getBuyOrderId() : trade.getSellOrderId());
        ExchangeOrder second = lockOrder(buyFirst ? trade.getSellOrderId() : trade.getBuyOrderId());
        ExchangeOrder buy = buyFirst ? first : second;
        ExchangeOrder sell = buyFirst ? second : first;
        if (buy.getDirection() != ExchangeOrderDirection.BUY || sell.getDirection() != ExchangeOrderDirection.SELL
                || !buy.getSymbol().equals(trade.getSymbol()) || !sell.getSymbol().equals(trade.getSymbol())) {
            throw new IllegalStateException("Order tidak sesuai dengan fill Spot");
        }
        boolean buyApplied = exchangeOrderDetailService.existsFill(buy.getOrderId(), trade.getTradeId());
        boolean sellApplied = exchangeOrderDetailService.existsFill(sell.getOrderId(), trade.getTradeId());
        if (buyApplied != sellApplied) throw new IllegalStateException("Isi ledger Spot tidak konsisten");
        if (buyApplied) {
            if (!exchangeOrderDetailService.matchesFill(buy.getOrderId(), trade.getTradeId(), trade.getPrice(),
                    trade.getAmount(), trade.getBuyTurnover(), trade.getTime())
                    || !exchangeOrderDetailService.matchesFill(sell.getOrderId(), trade.getTradeId(), trade.getPrice(),
                    trade.getAmount(), trade.getSellTurnover(), trade.getTime())) {
                throw new IllegalStateException("ID fill Spot sama dengan isi yang berbeda");
            }
            return false;
        }
        ExchangeCoin coin = exchangeCoinService.findBySymbol(trade.getSymbol());
        if (coin == null || coin.getFee() == null || coin.getFee().signum() < 0 || coin.getFee().compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalStateException("Tarif biaya Spot tidak valid");
        }
        long low = Math.min(buy.getMemberId(), sell.getMemberId());
        long high = Math.max(buy.getMemberId(), sell.getMemberId());
        jdbc.queryForList("SELECT id FROM member_wallet WHERE member_id = ? ORDER BY coin_id FOR UPDATE", Long.class, low);
        if (high != low) jdbc.queryForList("SELECT id FROM member_wallet WHERE member_id = ? ORDER BY coin_id FOR UPDATE", Long.class, high);
        settleSide(buy, trade, coin.getFee(), secondReferrerAward);
        settleSide(sell, trade, coin.getFee(), secondReferrerAward);
        return true;
    }

    @Transactional
    public void requestCancel(String orderId) {
        ExchangeOrder order = lockOrder(orderId);
        if (order.getStatus() == ExchangeOrderStatus.TRADING) enqueue(order, "CANCEL");
    }

    private void enqueue(ExchangeOrder order, String kind) {
        jdbc.update("INSERT INTO spot_order_outbox(order_id, kind, body) VALUES (?,?,?) ON DUPLICATE KEY UPDATE id=id",
                order.getOrderId(), kind, order.toString());
    }

    private ExchangeOrder lockOrder(String orderId) {
        ExchangeOrder order = exchangeOrderRepository.lockByOrderId(orderId);
        if (order == null) throw new IllegalStateException("Order Spot tidak ditemukan");
        return order;
    }

    private static boolean positive(BigDecimal value) { return value != null && value.signum() > 0; }

    private static BigDecimal reserved(ExchangeOrder order) {
        return order.getDirection() == ExchangeOrderDirection.BUY && order.getType() == ExchangeOrderType.LIMIT_PRICE
                ? order.getAmount().multiply(order.getPrice()) : order.getAmount();
    }

    private static BigDecimal spent(ExchangeOrder order, BigDecimal amount, BigDecimal turnover) {
        return order.getDirection() == ExchangeOrderDirection.BUY ? turnover : amount;
    }

    private void settleSide(ExchangeOrder order, ExchangeTrade trade, BigDecimal feeRate, boolean secondReferrerAward) {
        boolean buy = order.getDirection() == ExchangeOrderDirection.BUY;
        BigDecimal turnover = buy ? trade.getBuyTurnover() : trade.getSellTurnover();
        BigDecimal nextAmount = order.getTradedAmount().add(trade.getAmount());
        BigDecimal nextTurnover = order.getTurnover().add(turnover);
        if (order.getStatus() != ExchangeOrderStatus.TRADING
                || spent(order, nextAmount, nextTurnover).compareTo(reserved(order)) > 0
                || (!(buy && order.getType() == ExchangeOrderType.MARKET_PRICE) && nextAmount.compareTo(order.getAmount()) > 0)) {
            throw new IllegalStateException("Fill melebihi sisa order Spot");
        }
        BigDecimal gross = buy ? trade.getAmount() : turnover;
        BigDecimal fee = gross.multiply(feeRate).setScale(16, java.math.RoundingMode.DOWN);
        BigDecimal credit = gross.subtract(fee);
        BigDecimal debit = spent(order, trade.getAmount(), turnover);
        String income = buy ? order.getCoinSymbol() : order.getBaseSymbol();
        String outcome = buy ? order.getBaseSymbol() : order.getCoinSymbol();
        MemberWallet to = memberWalletService.findByCoinUnitAndMemberId(income, order.getMemberId());
        MemberWallet from = memberWalletService.findByCoinUnitAndMemberId(outcome, order.getMemberId());
        if (from == null || to == null
                || walletDao.decreaseFrozen(from.getId(), debit) != 1
                || walletDao.increaseBalance(to.getId(), credit) != 1) {
            throw new IllegalStateException("Mutasi saldo Spot tidak lengkap");
        }
        jdbc.update("INSERT INTO spot_order_fill(order_id, trade_id, price, amount, turnover, fee, time) VALUES (?,?,?,?,?,?,?)",
                order.getOrderId(), trade.getTradeId(), trade.getPrice(), trade.getAmount(), turnover, fee, trade.getTime());
        order.setTradedAmount(nextAmount);
        order.setTurnover(nextTurnover);
        ledger(order.getMemberId(), income, credit, fee);
        ledger(order.getMemberId(), outcome, debit.negate(), BigDecimal.ZERO);
        if (!buy && fee.signum() > 0) {
            promoteReward(fee, memberService.findOne(order.getMemberId()), income, secondReferrerAward);
        }
    }

    private void ledger(long memberId, String symbol, BigDecimal amount, BigDecimal fee) {
        MemberTransaction transaction = new MemberTransaction();
        transaction.setMemberId(memberId);
        transaction.setSymbol(symbol);
        transaction.setAmount(amount);
        transaction.setFee(fee);
        transaction.setAddress("");
        transaction.setType(TransactionType.EXCHANGE);
        transaction.setDiscountFee("0");
        transaction.setRealFee(fee.toPlainString());
        transactionService.save(transaction);
    }

    public List<ExchangeOrderDetail> getAggregation(String orderId) {
        return exchangeOrderDetailService.findAllByOrderId(orderId);
    }


    /**
     * Skema baru komisi kanal untuk perdagangan antaraset kripto
     * @param member
     * @param symbol
     * @param fee
     */
//    public void processChannelReward(Member member,String symbol,BigDecimal fee){
//        MemberWallet channelWallet =  memberWalletService.findByCoinUnitAndMemberId(symbol,member.getChannelId());
//        if(channelWallet != null && fee.compareTo(BigDecimal.ZERO) > 0 ){
//            BigDecimal amount = fee.multiply(channelExchangeRate);
//            memberWalletService.increaseBalance(channelWallet.getId(),amount);
//            MemberTransaction memberTransaction = new MemberTransaction();
//            memberTransaction.setAmount(amount);
//            memberTransaction.setFee(BigDecimal.ZERO);
//            memberTransaction.setMemberId(member.getChannelId());
//            memberTransaction.setSymbol(symbol);
//            memberTransaction.setType(TransactionType.CHANNEL_AWARD);
//            transactionService.save(memberTransaction);
//        }
//    }

    /**
     * Komisi dari biaya transaksi
     *
     * @param fee                 Biaya transaksi
     * @param member              Pemilik order
     * @param incomeSymbol        Jenis aset
     * @param secondReferrerAward Pengaturan pembayaran komisi untuk pemberi referensi tingkat kedua
     */
    public void promoteReward(BigDecimal fee, Member member, String incomeSymbol, boolean secondReferrerAward) {
        RewardPromotionSetting rewardPromotionSetting = rewardPromotionSettingService.findByType(PromotionRewardType.EXCHANGE_TRANSACTION);
        if (rewardPromotionSetting != null && member.getInviterId() != null) {
            if (!(DateUtil.diffDays(new Date(), member.getRegistrationTime()) > rewardPromotionSetting.getEffectiveTime())) {
                Member member1 = memberService.findOne(member.getInviterId());
                MemberWallet memberWallet = memberWalletService.findByCoinUnitAndMemberId(incomeSymbol, member1.getId());
                JSONObject jsonObject = JSONObject.parseObject(rewardPromotionSetting.getInfo());
                BigDecimal reward = BigDecimalUtils.mulRound(fee, BigDecimalUtils.getRate(jsonObject.getBigDecimal("one")), 8);
                if (reward.compareTo(BigDecimal.ZERO) > 0) {
                    memberWalletService.increaseBalance(memberWallet.getId(), reward);
                    MemberTransaction memberTransaction = new MemberTransaction();
                    memberTransaction.setAmount(reward);
                    memberTransaction.setFee(BigDecimal.ZERO);
                    memberTransaction.setMemberId(member1.getId());
                    memberTransaction.setSymbol(incomeSymbol);
                    memberTransaction.setType(TransactionType.PROMOTION_AWARD);
                    memberTransaction.setDiscountFee("0");
                    memberTransaction.setRealFee("0");
                    memberTransaction = transactionService.save(memberTransaction);
                    RewardRecord rewardRecord1 = new RewardRecord();
                    rewardRecord1.setAmount(reward);
                    rewardRecord1.setCoin(memberWallet.getCoin());
                    rewardRecord1.setMember(member1);
                    rewardRecord1.setRemark(rewardPromotionSetting.getType().getCnName());
                    rewardRecord1.setType(RewardRecordType.PROMOTION);
                    rewardRecordService.save(rewardRecord1);
                }

                // Atur pembayaran komisi referensi; jika nilainya false, pemberi referensi tingkat kedua tidak menerima komisi
                if (secondReferrerAward == false) {
                    log.info("Flag kontrol : secondReferrerAward ={} , komisi referral tingkat kedua dilewati", secondReferrerAward);
                    return;
                }
                if (member1.getInviterId() != null && !(DateUtil.diffDays(new Date(), member1.getRegistrationTime()) > rewardPromotionSetting.getEffectiveTime())) {
                    Member member2 = memberService.findOne(member1.getInviterId());
                    MemberWallet memberWallet1 = memberWalletService.findByCoinUnitAndMemberId(incomeSymbol, member2.getId());
                    BigDecimal reward1 = BigDecimalUtils.mulRound(fee, BigDecimalUtils.getRate(jsonObject.getBigDecimal("two")), 8);
                    if (reward1.compareTo(BigDecimal.ZERO) > 0) {
                        //memberWallet1.setBalance(BigDecimalUtils.add(memberWallet1.getBalance(), reward));
                        memberWalletService.increaseBalance(memberWallet1.getId(), reward);
                        MemberTransaction memberTransaction = new MemberTransaction();
                        memberTransaction.setAmount(reward1);
                        memberTransaction.setFee(BigDecimal.ZERO);
                        memberTransaction.setMemberId(member2.getId());
                        memberTransaction.setSymbol(incomeSymbol);
                        memberTransaction.setType(TransactionType.PROMOTION_AWARD);
                        transactionService.save(memberTransaction);
                        
                        RewardRecord rewardRecord1 = new RewardRecord();
                        rewardRecord1.setAmount(reward1);
                        rewardRecord1.setCoin(memberWallet1.getCoin());
                        rewardRecord1.setMember(member2);
                        rewardRecord1.setRemark(rewardPromotionSetting.getType().getCnName());
                        rewardRecord1.setType(RewardRecordType.PROMOTION);
                        rewardRecordService.save(rewardRecord1);
                    }
                }
            }
        }
    }

    /**
     * Cari semua order yang belum selesai
     *
     * @param symbol Simbol pasangan perdagangan
     * @return
     */
    public List<ExchangeOrder> findAllTradingOrderBySymbol(String symbol) {
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.findAll(specification);
    }

    @Override
    public List<ExchangeOrder> findAll() {
        return exchangeOrderRepository.findAll();
    }

    public ExchangeOrder findOne(String id) {
        return exchangeOrderRepository.findOne(id);
    }

    @Transactional(readOnly = true)
    public PageResult<ExchangeOrder> queryWhereOrPage(List<Predicate> predicates, Integer pageNo, Integer pageSize) {
        List<ExchangeOrder> list;
        JPAQuery<ExchangeOrder> jpaQuery = queryFactory.selectFrom(QExchangeOrder.exchangeOrder);
        if (predicates != null) {
            jpaQuery.where(predicates.toArray(new BooleanExpression[predicates.size()]));
        }
        jpaQuery.orderBy(QExchangeOrder.exchangeOrder.time.desc());
        if (pageNo != null && pageSize != null) {
            list = jpaQuery.offset((pageNo - 1) * pageSize).limit(pageSize).fetch();
        } else {
            list = jpaQuery.fetch();
        }
        PageResult<ExchangeOrder> result = new PageResult<>(list, jpaQuery.fetchCount());
        result.setNumber(pageNo);
        result.setSize(pageSize);
        return result;
    }

    @Transactional
    public void tradeCompleted(String id, BigDecimal amount, BigDecimal turnover) {
        finalizeOrder(id, amount, turnover, ExchangeOrderStatus.COMPLETED);
    }

    @Transactional
    public void cancelOrder(String id, BigDecimal amount, BigDecimal turnover) {
        finalizeOrder(id, amount, turnover, ExchangeOrderStatus.CANCELED);
    }

    private void finalizeOrder(String id, BigDecimal amount, BigDecimal turnover, ExchangeOrderStatus status) {
        ExchangeOrder order = lockOrder(id);
        if (amount == null || turnover == null || order.getTradedAmount().compareTo(amount) != 0
                || order.getTurnover().compareTo(turnover) != 0) {
            throw new IllegalStateException("Settlement fill Spot belum cocok dengan status akhir");
        }
        if (order.getStatus() == status) return;
        if (order.getStatus() != ExchangeOrderStatus.TRADING) {
            throw new IllegalStateException("Status akhir order Spot bertentangan");
        }
        if (status == ExchangeOrderStatus.COMPLETED && !order.isCompleted()) {
            throw new IllegalStateException("Order Spot belum terisi penuh");
        }
        BigDecimal refund = reserved(order).subtract(spent(order, amount, turnover));
        if (refund.signum() < 0) throw new IllegalStateException("Saldo beku Spot tidak seimbang");
        if (refund.signum() > 0) {
            String symbol = order.getDirection() == ExchangeOrderDirection.BUY ? order.getBaseSymbol() : order.getCoinSymbol();
            MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(symbol, order.getMemberId());
            if (wallet == null || walletDao.thawBalance(wallet.getId(), refund) != 1) {
                throw new IllegalStateException("Pengembalian saldo Spot gagal");
            }
        }
        order.setStatus(status);
        if (status == ExchangeOrderStatus.CANCELED) order.setCanceledTime(System.currentTimeMillis());
        else order.setCompletedTime(System.currentTimeMillis());
    }


    /**
     * Ambil jumlah pembatalan hari ini untuk pasangan perdagangan tertentu
     *
     * @param uid
     * @param symbol
     * @return
     */
    public long findTodayOrderCancelTimes(Long uid, String symbol) {
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("memberId", uid, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.CANCELED, false));
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        long startTick = calendar.getTimeInMillis();
        calendar.add(Calendar.HOUR_OF_DAY, 24);
        long endTick = calendar.getTimeInMillis();
        specification.add(Restrictions.gte("canceledTime", startTick, false));
        specification.add(Restrictions.lt("canceledTime", endTick, false));
        return exchangeOrderRepository.count(specification);
    }

    /**
     * Hitung jumlah order yang sedang diperdagangkan
     *
     * @param uid
     * @param symbol
     * @return
     */
    public long findCurrentTradingCount(Long uid, String symbol) {
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("memberId", uid, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.count(specification);
    }

    public long findCurrentTradingCount(Long uid, String symbol, ExchangeOrderDirection direction) {
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("memberId", uid, false));
        specification.add(Restrictions.eq("direction", direction, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        return exchangeOrderRepository.count(specification);
    }

    public List<ExchangeOrder> findOvertimeOrder(String symbol, int maxTradingTime) {
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        specification.add(Restrictions.eq("symbol", symbol, false));
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.SECOND, -maxTradingTime);
        long tickTime = calendar.getTimeInMillis();
        specification.add(Restrictions.lt("time", tickTime, false));
        return exchangeOrderRepository.findAll(specification);
    }

    /**
     * Cari order yang sesuai dengan status yang ditentukan
     *
     * @param cancelTime
     * @return
     */
    public List<ExchangeOrder> queryExchangeOrderByTime(long cancelTime) {
        return exchangeOrderRepository.queryExchangeOrderByTime(cancelTime);
    }
    public List<ExchangeOrder> queryExchangeOrderByTimeById(long cancelTime,long sellMemberId,long buyMemberId) {
        return exchangeOrderRepository.queryExchangeOrderByTimeById(cancelTime,sellMemberId,buyMemberId);
    }

    /**
     * Cari order yang sesuai dengan status yang ditentukan
     *
     * @param cancelTime
     * @return
     */

    public List<ExchangeOrder> queryExchangeOrderByTimeById(long cancelTime) {
        return exchangeOrderRepository.queryExchangeOrderByTimeById(cancelTime);
    }
    /**
     * Endpoint API untuk mencari order
     *
     * @param memberId
     * @param symbol
     * @param direction
     * @return
     */
    public Page<ExchangeOrder> findCurrentTradingOrderForApi(long memberId, String symbol, ExchangeOrderDirection direction, int pageNo, int pageSize) {
        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "time"));
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);
        Criteria<ExchangeOrder> specification = new Criteria<ExchangeOrder>();
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("status", ExchangeOrderStatus.TRADING, false));
        specification.add(Restrictions.eq("direction", direction, false));
        return exchangeOrderRepository.findAll(specification, pageRequest);
    }


    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        exchangeOrderRepository.delete(id);
    }
}

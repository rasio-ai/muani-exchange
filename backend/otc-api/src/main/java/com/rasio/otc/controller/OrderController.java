package com.rasio.otc.controller;

import com.rasio.exchange.core.entity.OrderDetailAggregation;
import com.rasio.exchange.core.entity.OrderTypeEnum;
import com.rasio.exchange.core.service.OrderDetailAggregationService;
import com.rasio.otc.entity.AppealApply;
import com.rasio.otc.entity.OrderDetail;
import com.rasio.otc.entity.PayInfo;
import com.rasio.otc.entity.PreOrderInfo;
import com.rasio.otc.entity.ScanOrder;
import com.rasio.otc.infra.LocalOtcPayments;
import com.rasio.shared.constant.AdvertiseControlStatus;
import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.OrderStatus;
import com.rasio.shared.constant.PriceType;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.Advertise;
import com.rasio.shared.entity.Appeal;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.Order;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.entity.QMember;
import com.rasio.shared.service.AdvertiseService;
import com.rasio.shared.service.AppealService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.OrderService;

import com.rasio.shared.util.MarketRates;
import org.springframework.web.client.RestTemplate;


import com.rasio.otc.entity.chat.ChatMessageRecord;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.es.ESUtils;
import com.rasio.otc.event.OrderEvent;
import com.rasio.shared.exception.InformationExpiredException;
import com.rasio.shared.pagination.PageResult;

import com.rasio.shared.util.BindingResultUtil;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.vendor.provider.SMSProvider;
import com.querydsl.core.types.dsl.BooleanExpression;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.math.BigDecimal;
import java.util.*;

import static com.rasio.shared.constant.BooleanEnum.IS_FALSE;
import static com.rasio.shared.constant.BooleanEnum.IS_TRUE;
import static com.rasio.otc.infra.LocalOtcPayments.BANK;
import static com.rasio.otc.infra.LocalOtcPayments.GOPAY;
import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static com.rasio.shared.util.BigDecimalUtils.*;
import static org.springframework.util.Assert.isTrue;
import static org.springframework.util.Assert.notNull;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-12-11
 */
@RestController
@RequestMapping(value = "/order", method = RequestMethod.POST)
@Slf4j
public class OrderController {

   /* private static Logger logger = LoggerFactory.getLogger(OrderController.class);*/

    @Autowired
    private OrderService orderService;

    @Autowired
    private AdvertiseService advertiseService;

    @Autowired
    private LocalOtcPayments localPayments;

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberWalletService memberWalletService;

    @Autowired
    private RestTemplate marketHttp;

    @Autowired
    private OrderEvent orderEvent;

    @Autowired
    private AppealService appealService;

    @Autowired
    private LocaleMessageSourceService msService;

    @Autowired
    private OrderDetailAggregationService orderDetailAggregationService;

    @Autowired
    private MemberTransactionService memberTransactionService;


    @Value("${spark.system.order.sms:1}")
    private int notice;

    @Autowired
    private SMSProvider smsProvider;

    @Autowired
    private MongoTemplate mongoTemplate ;
    @Autowired
    private ESUtils esUtils;


    /**
     * Pratinjau jual atau beli
     *
     * @param id
     * @return
     */
    @RequestMapping(value = "pre", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public MessageResult preOrderInfo(long id) {
        Advertise advertise = advertiseService.findOne(id);
        notNull(advertise, msService.getMessage("PARAMETER_ERROR"));
        isTrue(advertise.getStatus() == AdvertiseControlStatus.PUT_ON_SHELVES, msService.getMessage("PARAMETER_ERROR"));
        Set<String> modes = localPayments.adModes(advertise);
        Member member = advertise.getMember();
        isTrue(LocalOtcPayments.verifiedRecipient(member), msService.getMessage("NO_REALNAME"));
        localPayments.requireAdDestinations(modes, advertise.getAdvertiseType(), member);
        OtcCoin otcCoin = advertise.getCoin();
        isTrue(otcCoin != null && otcCoin.getStatus() == CommonStatus.NORMAL && advertise.getAdvertiseType() != null
                && advertise.getTimeLimit() != null && advertise.getTimeLimit() > 0, msService.getMessage("PARAMETER_ERROR"));
        PreOrderInfo preOrderInfo = PreOrderInfo.builder()
                .fiatCurrency("IDR")
                .advertiseType(advertise.getAdvertiseType())
                .country(advertise.getCountry().getZhName())
                .emailVerified(member.getEmail() == null ? IS_FALSE : IS_TRUE)
                .idCardVerified(member.getIdNumber() == null ? IS_FALSE : IS_TRUE)
                .maxLimit(advertise.getMaxLimit())
                .minLimit(advertise.getMinLimit())
                .number(advertise.getRemainAmount())
                .otcCoinId(otcCoin.getId())
                .payMode(String.join(",", modes))
                .phoneVerified(member.getMobilePhone() == null ? IS_FALSE : IS_TRUE)
                .timeLimit(advertise.getTimeLimit())
                .transactions(member.getTransactions())
                .unit(otcCoin.getUnit())
                .username(member.getUsername())
                .remark(advertise.getRemark())
                .build();
        // Batas jumlah aset yang dapat diperdagangkan.
        if (advertise.getAdvertiseType() == AdvertiseType.SELL) {
            notNull(otcCoin.getJyRate(), msService.getMessage("PARAMETER_ERROR"));
            BigDecimal maxTransactions = divDown(advertise.getRemainAmount(), add(BigDecimal.ONE, getRate(otcCoin.getJyRate())));
            preOrderInfo.setMaxTradableAmount(maxTransactions);
        } else {
            preOrderInfo.setMaxTradableAmount(advertise.getRemainAmount());
        }
        preOrderInfo.setPrice(tradePrice(advertise, otcCoin));
        MessageResult result = MessageResult.success();
        result.setData(preOrderInfo);
        return result;
    }

    /**
     * Beli aset
     *
     * @param id
     * @param coinId
     * @param price
     * @param money
     * @param amount
     * @param remark
     * @param user
     * @return
     * @throws InformationExpiredException
     */
    @RequestMapping(value = "buy", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public MessageResult buy(long id, long coinId, BigDecimal price, BigDecimal money,
                             BigDecimal amount, String remark,
                             @RequestParam(value = "mode", defaultValue = "0") Integer mode,
                             @SessionAttribute(SESSION_MEMBER) AuthMember user) throws InformationExpiredException {
        Advertise advertise = advertiseService.findOne(id);
        if (advertise == null || advertise.getAdvertiseType() != AdvertiseType.SELL) {
            return MessageResult.error(msService.getMessage("PARAMETER_ERROR"));
        }
        Member recipient = advertise.getMember();
        isTrue(LocalOtcPayments.verifiedRecipient(recipient), msService.getMessage("NO_REALNAME"));
        isTrue(!Objects.equals(user.getId(), recipient.getId()), msService.getMessage("NOT_ALLOW_BUY_BY_SELF"));
        Set<String> modes = localPayments.adModes(advertise);
        OtcCoin otcCoin = checkTrade(advertise, coinId, price, money, amount, mode);
        Member member = memberService.findOne(user.getId());
        isTrue(member != null && member.getStatus() == CommonStatus.NORMAL, msService.getMessage("MEMBER_NOT_EXISTS"));
        BigDecimal commission = commission(amount, otcCoin, member);
        Order order = new Order();
        order.setStatus(OrderStatus.NONPAYMENT);
        order.setAdvertiseId(advertise.getId());
        order.setAdvertiseType(advertise.getAdvertiseType());
        order.setCoin(otcCoin);
        order.setCommission(commission);
        order.setCountry(advertise.getCountry().getZhName());
        order.setCustomerId(user.getId());
        order.setCustomerName(user.getName());
        order.setCustomerRealName(member.getRealName());
        order.setMemberId(advertise.getMember().getId());
        order.setMemberName(advertise.getMember().getUsername());
        order.setMemberRealName(advertise.getMember().getRealName());
        order.setMaxLimit(advertise.getMaxLimit());
        order.setMinLimit(advertise.getMinLimit());
        order.setMoney(money);
        order.setNumber(sub(amount, commission));
        order.setPrice(price);
        order.setRemark(remark);
        order.setTimeLimit(advertise.getTimeLimit());
        String goPayPhone = setDestinations(order, modes, recipient);
        if (!advertiseService.updateAdvertiseAmountForBuy(advertise.getId(), amount)) {
            throw new InformationExpiredException("Information Expired");
        }
        Order order1 = orderService.saveOrder(order);
        if (order1 != null) {
            if (goPayPhone != null) localPayments.saveOrderDestination(order1, recipient.getId(), goPayPhone);
            if (notice==1){
                try {
                    smsProvider.sendMessageByTempId(advertise.getMember().getMobilePhone(), advertise.getCoin().getUnit()+"##"+user.getName(),"9499");
                } catch (Exception e) {
                    log.error("Gagal mengirim SMS pesanan.");
                    e.printStackTrace();
                }
            }
            /**
             * Simpan balasan otomatis di MongoDB setelah membuat pesanan.
             */
           if(advertise.getAuto()==BooleanEnum.IS_TRUE){
               ChatMessageRecord chatMessageRecord = new ChatMessageRecord();
               chatMessageRecord.setOrderId(order1.getOrderSn());
               chatMessageRecord.setUidFrom(order1.getMemberId().toString());
               chatMessageRecord.setUidTo(order1.getCustomerId().toString());
               chatMessageRecord.setNameFrom(order1.getMemberName());
               chatMessageRecord.setNameTo(order1.getCustomerName());
               chatMessageRecord.setContent(advertise.getAutoword());
               chatMessageRecord.setSendTime(Calendar.getInstance().getTimeInMillis());
               chatMessageRecord.setSendTimeStr(DateUtil.getDateTime());
               //Simpan pesan balasan otomatis.
               mongoTemplate.insert(chatMessageRecord,"chat_message");
           }
            MessageResult result = MessageResult.success(msService.getMessage("CREATE_ORDER_SUCCESS"));
            result.setData(order1.getOrderSn().toString());
            return result;
        } else {
            throw new InformationExpiredException("Information Expired");
        }
    }

    /**
     * Jual aset
     *
     * @param id
     * @param coinId
     * @param price
     * @param money
     * @param amount
     * @param remark
     * @param user
     * @return
     * @throws InformationExpiredException
     */
    @RequestMapping(value = "sell", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public MessageResult sell(long id, long coinId, BigDecimal price, BigDecimal money,
                              BigDecimal amount, String remark,
                              @RequestParam(value = "mode", defaultValue = "0") Integer mode,
                              @SessionAttribute(SESSION_MEMBER) AuthMember user) throws InformationExpiredException {
        Advertise advertise = advertiseService.findOne(id);
        if (advertise == null || advertise.getAdvertiseType() != AdvertiseType.BUY) {
            return MessageResult.error(msService.getMessage("PARAMETER_ERROR"));
        }
        Member advertiser = advertise.getMember();
        isTrue(LocalOtcPayments.verifiedRecipient(advertiser), msService.getMessage("NO_REALNAME"));
        isTrue(!Objects.equals(user.getId(), advertiser.getId()), msService.getMessage("NOT_ALLOW_SELL_BY_SELF"));
        Set<String> modes = localPayments.adModes(advertise);
        OtcCoin otcCoin = checkTrade(advertise, coinId, price, money, amount, mode);
        BigDecimal commission = commission(amount, otcCoin, advertiser);
        Member member = memberService.findOne(user.getId());
        isTrue(LocalOtcPayments.verifiedRecipient(member), msService.getMessage("NO_REALNAME"));
        MemberWallet wallet = memberWalletService.findByOtcCoinAndMemberId(otcCoin, user.getId());
        isTrue(wallet != null && compare(wallet.getBalance(), amount), msService.getMessage("INSUFFICIENT_BALANCE"));
        Order order = new Order();
        order.setStatus(OrderStatus.NONPAYMENT);
        order.setAdvertiseId(advertise.getId());
        order.setAdvertiseType(advertise.getAdvertiseType());
        order.setCoin(otcCoin);
        order.setCommission(commission);
        order.setCountry(advertise.getCountry().getZhName());
        order.setCustomerId(user.getId());
        order.setCustomerName(user.getName());
        order.setCustomerRealName(member.getRealName());
        order.setMemberId(advertise.getMember().getId());
        order.setMemberName(advertise.getMember().getUsername());
        order.setMemberRealName(advertise.getMember().getRealName());
        order.setMaxLimit(advertise.getMaxLimit());
        order.setMinLimit(advertise.getMinLimit());
        order.setMoney(money);
        order.setNumber(amount);
        order.setPrice(price);
        order.setRemark(remark);
        order.setTimeLimit(advertise.getTimeLimit());
        String goPayPhone = setDestinations(order, modes, member);
        if (!advertiseService.updateAdvertiseAmountForBuy(advertise.getId(), amount)) {
            throw new InformationExpiredException("Information Expired");
        }
        if (!(memberWalletService.freezeBalance(wallet, amount).getCode() == 0)) {
            throw new InformationExpiredException("Information Expired");
        }
        Order order1 = orderService.saveOrder(order);
        if (order1 != null) {
            if (goPayPhone != null) localPayments.saveOrderDestination(order1, member.getId(), goPayPhone);
            if (notice==1){
                try {
                    smsProvider.sendMessageByTempId(advertise.getMember().getMobilePhone(), advertise.getCoin().getUnit()+"##"+user.getName(),"9499");
                } catch (Exception e) {
                    log.error("Gagal mengirim SMS pesanan.");
                    e.printStackTrace();
                }
            }
            MessageResult result = MessageResult.success(msService.getMessage("CREATE_ORDER_SUCCESS"));
            result.setData(order1.getOrderSn());
            return result;
        } else {
            throw new InformationExpiredException("Information Expired");
        }
    }

    private OtcCoin checkTrade(Advertise ad, long coinId, BigDecimal price, BigDecimal money, BigDecimal amount, Integer mode) {
        isTrue(ad.getStatus() == AdvertiseControlStatus.PUT_ON_SHELVES, msService.getMessage("ALREADY_PUT_OFF"));
        OtcCoin coin = ad.getCoin();
        isTrue(coin != null && coin.getStatus() == CommonStatus.NORMAL && Objects.equals(coin.getId(), coinId) && ad.getPriceType() != null
                && ad.getTimeLimit() != null && ad.getTimeLimit() > 0, msService.getMessage("PARAMETER_ERROR"));
        isTrue(LocalOtcPayments.positiveDecimal(price, 2) && LocalOtcPayments.positiveDecimal(money, 2)
                && LocalOtcPayments.positiveDecimal(amount, 8), msService.getMessage("NUMBER_ERROR"));
        isTrue(isEqual(price, tradePrice(ad, coin)), msService.getMessage("PRICE_EXPIRED"));
        isTrue(mode != null && (mode == 0 || mode == 1), msService.getMessage("PARAMETER_ERROR"));
        isTrue(mode == 0 ? isEqual(div(money, price), amount) : isEqual(mulRound(amount, price, 2), money),
                msService.getMessage("NUMBER_ERROR"));
        isTrue(LocalOtcPayments.positiveDecimal(ad.getMinLimit(), 2)
                && LocalOtcPayments.positiveDecimal(ad.getMaxLimit(), 2), msService.getMessage("PARAMETER_ERROR"));
        isTrue(compare(money, ad.getMinLimit()), msService.getMessage("MONEY_MIN") + ad.getMinLimit() + " IDR");
        isTrue(compare(ad.getMaxLimit(), money), msService.getMessage("MONEY_MAX") + ad.getMaxLimit() + " IDR");
        isTrue(ad.getRemainAmount() != null && compare(ad.getRemainAmount(), amount), msService.getMessage("AMOUNT_NOT_ENOUGH"));
        return coin;
    }

    private BigDecimal tradePrice(Advertise ad, OtcCoin coin) {
        BigDecimal price = ad.getPrice();
        notNull(ad.getPriceType(), msService.getMessage("PARAMETER_ERROR"));
        if (ad.getPriceType() == PriceType.MUTATIVE) {
            BigDecimal market = MarketRates.read(marketHttp, "otc-idr/{coin}", coin.getUnit());
            isTrue(market != null && market.signum() > 0 && ad.getPremiseRate() != null, msService.getMessage("PRICE_EXPIRED"));
            price = mulRound(rate(ad.getPremiseRate()), market, 2);
        }
        isTrue(LocalOtcPayments.positiveDecimal(price, 2), msService.getMessage("PRICE_EXPIRED"));
        return price;
    }

    private BigDecimal commission(BigDecimal amount, OtcCoin coin, Member buyer) {
        if (buyer.getCertifiedBusinessStatus() == CertifiedBusinessStatus.VERIFIED
                && buyer.getMemberLevel() == MemberLevelEnum.IDENTIFICATION) return BigDecimal.ZERO;
        notNull(coin.getJyRate(), msService.getMessage("PARAMETER_ERROR"));
        BigDecimal fee = mulRound(amount, getRate(coin.getJyRate()));
        isTrue(fee.signum() >= 0 && amount.compareTo(fee) > 0, msService.getMessage("NUMBER_ERROR"));
        return fee;
    }

    private String setDestinations(Order order, Set<String> offered, Member recipient) {
        isTrue(Objects.equals(LocalOtcPayments.recipientId(order), recipient.getId()), msService.getMessage("PARAMETER_ERROR"));
        BankInfo bank = offered.contains(BANK) ? localPayments.bankDestination(recipient) : null;
        String goPayPhone = offered.contains(GOPAY) ? localPayments.profilePhone(recipient) : null;
        isTrue(bank != null || goPayPhone != null, msService.getMessage("AT_LEAST_SUPPORT_PAY"));
        if (order.getAdvertiseType() == AdvertiseType.SELL) {
            isTrue((!offered.contains(BANK) || bank != null) && (!offered.contains(GOPAY) || goPayPhone != null),
                    msService.getMessage("AT_LEAST_SUPPORT_PAY"));
        }
        order.setBankInfo(bank);
        order.setPayMode(bank == null ? GOPAY : goPayPhone == null ? BANK : BANK + "," + GOPAY);
        return goPayPhone;
    }

    /**
     * Pesanan saya
     *
     * @param user
     * @param status
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping(value = "self")
    public MessageResult myOrder(@SessionAttribute(SESSION_MEMBER) AuthMember user, OrderStatus status, int pageNo, int pageSize, String orderSn) {
        Page<Order> page = orderService.pageQuery(pageNo, pageSize, status, user.getId(), orderSn);
        List<Long> memberIdList=new ArrayList<>();
        page.forEach(order->{
            if(!memberIdList.contains(order.getMemberId())){
                memberIdList.add(order.getMemberId());
            }
            if(!memberIdList.contains(order.getCustomerId())){
                memberIdList.add(order.getCustomerId());
            }
        });
        List<BooleanExpression> booleanExpressionList = new ArrayList();
        booleanExpressionList.add(QMember.member.id.in(memberIdList));
        PageResult<Member> memberPage= memberService.queryWhereOrPage(booleanExpressionList,null,null);
        Page<ScanOrder> scanOrders = page.map(x -> ScanOrder.toScanOrder(x, user.getId()));
        for(ScanOrder scanOrder:scanOrders){
            for(Member member:memberPage.getContent()){
                if(scanOrder.getMemberId().equals(member.getId())){
                    scanOrder.setAvatar(member.getAvatar());
                }
            }
        }
        MessageResult result = MessageResult.success();
        result.setData(scanOrders);
        return result;
    }

    /**
     * Detail pesanan
     *
     * @param orderSn
     * @param user
     * @return
     */
    @RequestMapping(value = "detail")
    public MessageResult queryOrder(String orderSn, @SessionAttribute(SESSION_MEMBER) AuthMember user) {
        Order order = orderService.findOneByOrderSn(orderSn);
        if (order == null || !LocalOtcPayments.isParticipant(order, user.getId())) {
            return MessageResult.error(msService.getMessage("ORDER_NOT_EXISTS"));
        }
        MessageResult result = MessageResult.success();
        Member member = memberService.findOne(order.getMemberId());
        OrderDetail info = OrderDetail.builder().orderSn(orderSn)
                .unit(order.getCoin().getUnit())
                .status(order.getStatus())
                .amount(order.getNumber())
                .price(order.getPrice())
                .money(order.getMoney())
                .payTime(order.getPayTime())
                .createTime(order.getCreateTime())
                .timeLimit(order.getTimeLimit())
                .myId(user.getId()).memberMobile(member.getMobilePhone())
                .build();
        boolean buyAd = order.getAdvertiseType() == AdvertiseType.BUY;
        info.setPayInfo(PayInfo.builder().bankInfo(order.getBankInfo()).alipay(order.getAlipay())
                .wechatPay(order.getWechatPay()).goPayPhone(localPayments.orderDestination(order, user.getId()))
                .realName(buyAd ? order.getCustomerRealName() : order.getMemberRealName()).build());
        if (order.getMemberId().equals(user.getId())) {
            info.setHisId(order.getCustomerId());
            info.setOtherSide(order.getCustomerName());
            info.setCommission(order.getCommission());
            Member customer = memberService.findOne(order.getCustomerId());
            info.setMemberMobile(customer.getMobilePhone());
            info.setType(order.getAdvertiseType());
        } else {
            info.setHisId(order.getMemberId());
            info.setOtherSide(order.getMemberName());
            info.setCommission(BigDecimal.ZERO);
            info.setType(buyAd ? AdvertiseType.SELL : AdvertiseType.BUY);
        }
        result.setData(info);
        return result;
    }

    /**
     * Batalkan pesanan
     *
     * @param orderSn
     * @param user
     * @return
     */
    @RequestMapping(value = "cancel")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult cancelOrder(String orderSn, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws InformationExpiredException {
        Order order = orderService.findOneByOrderSn(orderSn);
        notNull(order, msService.getMessage("ORDER_NOT_EXISTS"));
        int ret = 0;
        if (order.getAdvertiseType().equals(AdvertiseType.BUY) && order.getMemberId().equals(user.getId())) {
            //Pemasang iklan beli adalah pembayar.
            ret = 1;
        } else if (order.getAdvertiseType().equals(AdvertiseType.SELL) && order.getCustomerId().equals(user.getId())) {
            //Pengambil iklan jual adalah pembayar.
            ret = 2;
        }
        isTrue(ret != 0, msService.getMessage("REQUEST_ILLEGAL"));
        isTrue(order.getStatus().equals(OrderStatus.NONPAYMENT) || order.getStatus().equals(OrderStatus.PAID), msService.getMessage("ORDER_NOT_ALLOW_CANCEL"));
        MemberWallet memberWallet;
        //Batalkan pesanan
        if (!(orderService.cancelOrder(order.getOrderSn()) > 0)) {
            throw new InformationExpiredException("Information Expired");
        }
        if (ret == 1) {
            //Perbarui iklan.
            //Pembatalan mengurangi jumlah transaksi tanpa menambah jumlah tersedia.
            if (!advertiseService.updateAdvertiseAmountForCancel(order.getAdvertiseId(), order.getNumber())) {
                throw new InformationExpiredException("Information Expired");
            }
            memberWallet = memberWalletService.findByOtcCoinAndMemberId(order.getCoin(), order.getCustomerId());
            MessageResult result = memberWalletService.thawBalance(memberWallet, order.getNumber());
            if (result.getCode() == 0) {
                return MessageResult.success(msService.getMessage("CANCEL_SUCCESS"));
            } else {
                throw new InformationExpiredException("Information Expired");
            }
        } else {
            //Perbarui iklan.
            if (!advertiseService.updateAdvertiseAmountForCancel(order.getAdvertiseId(), add(order.getNumber(), order.getCommission()))) {
                throw new InformationExpiredException("Information Expired");
            }
            memberWallet = memberWalletService.findByOtcCoinAndMemberId(order.getCoin(), order.getMemberId());
            MessageResult result = memberWalletService.thawBalance(memberWallet, add(order.getNumber(), order.getCommission()));
            if (result.getCode() == 0) {
                return MessageResult.success(msService.getMessage("CANCEL_SUCCESS"));
            } else {
                throw new InformationExpiredException("Information Expired");
            }
        }
    }

    /**
     * Tandai sudah bayar
     *
     * @param orderSn
     * @param user
     * @return
     */
    @RequestMapping(value = "pay")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult payOrder(String orderSn, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws InformationExpiredException {
        Order order = orderService.findOneByOrderSn(orderSn);
        notNull(order, msService.getMessage("ORDER_NOT_EXISTS"));
        int ret = 0;
        if (order.getAdvertiseType().equals(AdvertiseType.BUY) && order.getMemberId().equals(user.getId())) {
            //Pemasang iklan adalah pembayar.
            ret = 1;
        } else if (order.getAdvertiseType().equals(AdvertiseType.SELL) && order.getCustomerId().equals(user.getId())) {
            //Pengambil iklan.
            ret = 2;
        }
        isTrue(ret != 0, msService.getMessage("REQUEST_ILLEGAL"));
        isTrue(order.getStatus().equals(OrderStatus.NONPAYMENT), msService.getMessage("ORDER_STATUS_EXPIRED"));
        isTrue(compare(new BigDecimal(order.getTimeLimit()), DateUtil.diffMinute(order.getCreateTime())), msService.getMessage("ORDER_ALREADY_AUTO_CANCEL"));
        int is = orderService.payForOrder(orderSn);
        if (is > 0) {
            /**
             * Simpan ringkasan biaya pesanan OTC di MongoDB.
             */
            OrderDetailAggregation aggregation = new OrderDetailAggregation();
            BeanUtils.copyProperties(order,aggregation);
            aggregation.setUnit(order.getCoin().getUnit());
            aggregation.setOrderId(order.getOrderSn());
            aggregation.setFee(order.getCommission().doubleValue());
            aggregation.setAmount(order.getNumber().doubleValue());
            aggregation.setType(OrderTypeEnum.OTC);
            aggregation.setTime(Calendar.getInstance().getTimeInMillis());
            orderDetailAggregationService.save(aggregation);

            MessageResult result = MessageResult.success(msService.getMessage("PAY_SUCCESS"));
            result.setData(order);
            return result;
        } else {
            throw new InformationExpiredException("Information Expired");
        }

    }

    /**
     * Lepas aset pesanan
     *
     * @param orderSn
     * @param user
     * @return
     */
    @RequestMapping(value = "release")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult confirmRelease(String orderSn, String jyPassword, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Assert.hasText(jyPassword, msService.getMessage("MISSING_JYPASSWORD"));
        Member member = memberService.findOne(user.getId());
        String mbPassword = member.getJyPassword();
        Assert.hasText(mbPassword, msService.getMessage("NO_SET_JYPASSWORD"));
        Assert.isTrue(Md5.md5Digest(jyPassword + member.getSalt()).toLowerCase().equals(mbPassword), msService.getMessage("ERROR_JYPASSWORD"));
        Order order = orderService.findOneByOrderSn(orderSn);
        notNull(order, msService.getMessage("ORDER_NOT_EXISTS"));
        int ret = 0;
        if (order.getAdvertiseType().equals(AdvertiseType.BUY) && order.getCustomerId().equals(user.getId())) {
            //Pengambil iklan adalah pihak yang melepas aset.
            ret = 1;
        } else if (order.getAdvertiseType().equals(AdvertiseType.SELL) && order.getMemberId().equals(user.getId())) {
            //Pemasang iklan adalah pihak yang melepas aset.
            ret = 2;
        }
        isTrue(ret != 0, msService.getMessage("REQUEST_ILLEGAL"));
        isTrue(order.getStatus().equals(OrderStatus.PAID), msService.getMessage("ORDER_STATUS_EXPIRED"));
        if (ret == 1) {
            //Perbarui iklan.
            if (!advertiseService.updateAdvertiseAmountForRelease(order.getAdvertiseId(), order.getNumber())) {
                throw new InformationExpiredException("Information Expired");
            }
        } else {
            //Perbarui iklan.
            if (!advertiseService.updateAdvertiseAmountForRelease(order.getAdvertiseId(), add(order.getNumber(), order.getCommission()))) {
                throw new InformationExpiredException("Information Expired");
            }
        }
        //Lepas aset pesanan.
        if (!(orderService.releaseOrder(order.getOrderSn()) > 0)) {
            throw new InformationExpiredException("Information Expired");
        }
        //Perbarui saldo dompet.
        memberWalletService.transfer(order, ret);
        MemberTransaction memberTransaction = new MemberTransaction();
        MemberTransaction memberTransaction1 = new MemberTransaction();
        if (ret==1){
            memberTransaction.setSymbol(order.getCoin().getUnit());
            memberTransaction.setType(TransactionType.OTC_SELL);
            memberTransaction.setFee(BigDecimal.ZERO);
            memberTransaction.setMemberId(user.getId());
            memberTransaction.setAmount(order.getNumber());
            memberTransaction.setDiscountFee("0");
            memberTransaction.setRealFee("0");
            memberTransaction.setCreateTime(new Date());
            memberTransaction = memberTransactionService.save(memberTransaction);


            memberTransaction1.setAmount(order.getNumber());
            memberTransaction1.setType(TransactionType.OTC_BUY);
            memberTransaction1.setMemberId(order.getMemberId());
            memberTransaction1.setSymbol(order.getCoin().getUnit());
            memberTransaction1.setFee(order.getCommission());
            memberTransaction1.setDiscountFee("0");
            memberTransaction1.setRealFee(order.getCommission()+"");
            memberTransaction1.setCreateTime(new Date());
            memberTransaction1 = memberTransactionService.save(memberTransaction1);
        }else{
            memberTransaction.setSymbol(order.getCoin().getUnit());
            memberTransaction.setType(TransactionType.OTC_SELL);
            memberTransaction.setFee(order.getCommission());
            memberTransaction.setMemberId(user.getId());
            memberTransaction.setAmount(order.getNumber());
            memberTransaction.setDiscountFee("0");
            memberTransaction.setRealFee(order.getCommission()+"");
            memberTransaction.setCreateTime(new Date());
            memberTransaction = memberTransactionService.save(memberTransaction);

            memberTransaction1.setAmount(order.getNumber());
            memberTransaction1.setType(TransactionType.OTC_BUY);
            memberTransaction1.setMemberId(order.getCustomerId());
            memberTransaction1.setSymbol(order.getCoin().getUnit());
            memberTransaction1.setFee(BigDecimal.ZERO);

            memberTransaction1.setDiscountFee("0");
            memberTransaction1.setRealFee(order.getCommission()+"");
            memberTransaction1.setCreateTime(new Date());
            memberTransaction1 = memberTransactionService.save(memberTransaction1);
        }
        orderEvent.onOrderCompleted(order);
        return MessageResult.success(msService.getMessage("RELEASE_SUCCESS"));
    }

    /**
     * Ajukan sengketa
     *
     * @param appealApply
     * @param bindingResult
     * @param user
     * @return
     * @throws InformationExpiredException
     */
    @RequestMapping(value = "appeal")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult appeal(@Valid AppealApply appealApply, BindingResult bindingResult, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws InformationExpiredException {
        MessageResult result = BindingResultUtil.validate(bindingResult);
        if (result != null) {
            return result;
        }
        Order order = orderService.findOneByOrderSn(appealApply.getOrderSn());
        int ret = 0;
        if (order.getMemberId().equals(user.getId())) {
            ret = 1;
        } else if (order.getCustomerId().equals(user.getId())) {
            ret = 2;
        }
        isTrue(ret != 0, msService.getMessage("REQUEST_ILLEGAL"));
        isTrue(order.getStatus().equals(OrderStatus.PAID), msService.getMessage("NO_APPEAL"));
        if (!(orderService.updateOrderAppeal(order.getOrderSn()) > 0)) {
            throw new InformationExpiredException("Information Expired");
        }
        Appeal appeal = new Appeal();
        appeal.setInitiatorId(user.getId());
        if (ret == 1) {
            appeal.setAssociateId(order.getCustomerId());
        } else {
            appeal.setAssociateId(order.getMemberId());
        }
        appeal.setOrder(order);
        appeal.setRemark(appealApply.getRemark());
        Appeal appeal1 = appealService.save(appeal);
        if (appeal1 != null) {
            return MessageResult.success(msService.getMessage("APPEAL_SUCCESS"));
        } else {
            throw new InformationExpiredException("Information Expired");
        }
    }
}

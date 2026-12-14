package com.rasio.otc.event;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.Order;
import com.rasio.shared.entity.RewardPromotionSetting;
import com.rasio.shared.entity.RewardRecord;

import com.alibaba.fastjson.JSONObject;
import com.rasio.otc.coin.CoinExchangeFactory;
import com.rasio.shared.constant.PromotionRewardType;
import com.rasio.shared.constant.RewardRecordType;
import com.rasio.shared.dao.MemberDao;

import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.RewardPromotionSettingService;
import com.rasio.shared.service.RewardRecordService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import static com.rasio.shared.util.BigDecimalUtils.*;

import java.math.BigDecimal;
import java.util.Arrays;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-22
 */
@Service
public class OrderEvent {
    @Autowired
    private MemberDao memberDao;
    @Autowired
    private MemberWalletService memberWalletService;
    @Autowired
    private RewardRecordService rewardRecordService;
    @Autowired
    private RewardPromotionSettingService rewardPromotionSettingService;
    @Autowired
    private CoinExchangeFactory coins;

    public void onOrderCompleted(Order order) {
        Member member = memberDao.findOne(order.getMemberId());
        member.setTransactions(member.getTransactions() + 1);
        Member member1 = memberDao.findOne(order.getCustomerId());
        member1.setTransactions(member1.getTransactions() + 1);
        RewardPromotionSetting rewardPromotionSetting = rewardPromotionSettingService.findByType(PromotionRewardType.TRANSACTION);
        if (rewardPromotionSetting == null) return;
        String unit = order.getCoin().getUnit();
        BigDecimal usdt = coins.get("USDT");
        BigDecimal asset = coins.get(unit);
        BigDecimal equivalent = "USDT".equals(unit) ? BigDecimal.ONE : usdt == null || asset == null ? null : div(asset, usdt);
        // Kuotasi yang hilang tidak boleh menggagalkan pelepasan aset atau membuat kredit palsu.
        if (equivalent != null) {
            BigDecimal number = mulRound(order.getNumber(), equivalent);
            Member[] array = {member, member1};
            Arrays.stream(array).forEach(
                    x -> {
                        //Sesuaikan baris berikut jika pengembalian komisi memakai periode tertentu.
                        //if (x.getInviterId() != null&&!(DateUtil.diffDays(new Date(), x.getRegistrationTime()) > rewardPromotionSetting.getEffectiveTime())) {
                        //Komisi hanya untuk transaksi pertama.
                        if (x.getTransactions() == 1 && x.getInviterId() != null) {
                            Member member2 = memberDao.findOne(x.getInviterId());
                            MemberWallet memberWallet1 = memberWalletService.findByCoinAndMember(rewardPromotionSetting.getCoin(), member2);
                            BigDecimal amount1 = mulRound(number, getRate(JSONObject.parseObject(rewardPromotionSetting.getInfo()).getBigDecimal("one")));
                            memberWallet1.setBalance(add(memberWallet1.getBalance(), amount1));
                            memberWalletService.save(memberWallet1);
                            RewardRecord rewardRecord1 = new RewardRecord();
                            rewardRecord1.setAmount(amount1);
                            rewardRecord1.setCoin(rewardPromotionSetting.getCoin());
                            rewardRecord1.setMember(member2);
                            rewardRecord1.setRemark(rewardPromotionSetting.getType().getCnName());
                            rewardRecord1.setType(RewardRecordType.PROMOTION);
                            rewardRecordService.save(rewardRecord1);
                            if (member2.getInviterId() != null) {
                                Member member3 = memberDao.findOne(member2.getInviterId());
                                MemberWallet memberWallet2 = memberWalletService.findByCoinAndMember(rewardPromotionSetting.getCoin(), member3);
                                BigDecimal amount2 = mulRound(number, getRate(JSONObject.parseObject(rewardPromotionSetting.getInfo()).getBigDecimal("two")));
                                memberWallet2.setBalance(add(memberWallet2.getBalance(), amount2));
                                RewardRecord rewardRecord2 = new RewardRecord();
                                rewardRecord2.setAmount(amount2);
                                rewardRecord2.setCoin(rewardPromotionSetting.getCoin());
                                rewardRecord2.setMember(member3);
                                rewardRecord2.setRemark(rewardPromotionSetting.getType().getCnName());
                                rewardRecord2.setType(RewardRecordType.PROMOTION);
                                rewardRecordService.save(rewardRecord2);
                            }
                        }
                    }
            );
        }
    }
}

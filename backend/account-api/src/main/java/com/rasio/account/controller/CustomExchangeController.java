package com.rasio.account.controller;

import com.rasio.shared.controller.BaseController;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.CtcOrder;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.MessageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.math.BigDecimal;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

/**
 * Konversi aset dinamis (CExchange di frontend)
 */
@RestController
@RequestMapping("cexchange")
public class CustomExchangeController extends BaseController {

    //@Value("${cexchange.rate.usdt:}")
    private BigDecimal usdtRate;

    //@Value("${cexchange.rate.btc:}")
    private BigDecimal btcRate;

    //@Value("${cexchange.rate.eth:}")
    private BigDecimal ethRate;

    //@Value("${cexchange.rate.nextusdt:}")
    private BigDecimal nextUsdtRate;

    //@Value("${cexchange.rate.nextbtc:}")
    private BigDecimal nextBtcRate;

    //@Value("${cexchange.rate.nexteth:}")
    private BigDecimal nextEthRate;

    //@Value("${cexchange.rate.totalsupply:}")
    private BigDecimal totalSupply;

    @Autowired
    private MemberWalletService walletService;
    @Autowired
    private MemberTransactionService transactionService;

    @RequestMapping("get-exchange-rate")
    public MessageResult getRate() {
        JSONObject retObj = new JSONObject();
        retObj.put("usdtRate", usdtRate);
        retObj.put("btcRate", btcRate);
        retObj.put("ethRate", ethRate);
        retObj.put("nextUsdtRate", nextUsdtRate);
        retObj.put("nextBtcRate", nextBtcRate);
        retObj.put("nextEthRate", nextEthRate);
        retObj.put("totalSupply", totalSupply);
        return success(retObj);
    }

    @RequestMapping("do-exchange")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult doExchagne(@SessionAttribute(SESSION_MEMBER) AuthMember member, String baseUnit, BigDecimal amount, BigDecimal price) {
        String targetUnit = "BZB";

        BigDecimal needAmount = BigDecimal.ZERO;
//        if(baseUnit.equals("BTC")) needAmount = amount.divide(btcRate, BigDecimal.ROUND_HALF_DOWN).setScale(8);
//        if(baseUnit.equals("USDT")) needAmount = amount.divide(usdtRate, BigDecimal.ROUND_HALF_DOWN).setScale(4);
//        if(baseUnit.equals("ETH")) needAmount = amount.divide(ethRate, BigDecimal.ROUND_HALF_DOWN).setScale(8);
        needAmount = amount.multiply(price);
        // Periksa apakah saldo mencukupi
        MemberWallet needMW = walletService.findByCoinUnitAndMemberId(baseUnit, member.getId());
        if(needMW.getBalance().compareTo(needAmount) < 0) {
            return error("Balance is not enough");
        }
        // Jalankan konversi
        MemberWallet targetMW = walletService.findByCoinUnitAndMemberId(targetUnit, member.getId());
        // Tambah saldo aset tujuan
        walletService.increaseBalance(targetMW.getId(), amount);

        // Kurangi saldo aset dasar
        walletService.decreaseFrozen(needMW.getId(), needAmount);

        // Catat perubahan dana (penambahan)
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setFee(BigDecimal.ZERO);
        memberTransaction.setAmount(amount);
        memberTransaction.setMemberId(member.getId());
        memberTransaction.setSymbol(targetUnit);
        memberTransaction.setType(TransactionType.ACTIVITY_BUY);
        memberTransaction.setCreateTime(DateUtil.getCurrentDate());
        memberTransaction.setRealFee("0");
        memberTransaction.setDiscountFee("0");
        memberTransaction= transactionService.save(memberTransaction);

        // Catat perubahan dana (pengurangan)
        MemberTransaction memberTransactionOut = new MemberTransaction();
        memberTransactionOut.setFee(BigDecimal.ZERO);
        memberTransactionOut.setAmount(needAmount);
        memberTransactionOut.setMemberId(member.getId());
        memberTransactionOut.setSymbol(baseUnit);
        memberTransactionOut.setType(TransactionType.ACTIVITY_BUY);
        memberTransactionOut.setCreateTime(DateUtil.getCurrentDate());
        memberTransactionOut.setRealFee("0");
        memberTransactionOut.setDiscountFee("0");
        memberTransactionOut= transactionService.save(memberTransactionOut);

        return success("Exchange successful");
    }
}

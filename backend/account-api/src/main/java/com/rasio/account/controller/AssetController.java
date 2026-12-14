package com.rasio.account.controller;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.constant.WalletType;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.WalletTransRecord;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.WalletTransRecordService;
import com.rasio.shared.util.MessageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.text.ParseException;
import java.util.List;
import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

@RestController
@RequestMapping("/asset")
public class AssetController {
    @Autowired private MemberWalletService walletService;
    @Autowired private MemberTransactionService transactionService;
    @Autowired private WalletTransRecordService walletTransRecordService;

    @RequestMapping("wallet")
    public MessageResult findWallet(@SessionAttribute(SESSION_MEMBER) AuthMember member) {
        List<JSONObject> wallets = new java.util.ArrayList<>();
        for (MemberWallet wallet : walletService.findAllByMemberId(member.getId())) {
            JSONObject coin = new JSONObject();
            coin.put("unit", wallet.getCoin().getUnit());
            JSONObject balance = new JSONObject();
            balance.put("coin", coin);
            balance.put("balance", wallet.getBalance());
            balance.put("frozenBalance", wallet.getFrozenBalance());
            wallets.add(balance);
        }
        MessageResult mr = MessageResult.success("success");
        mr.setData(wallets);
        return mr;
    }

    @RequestMapping("transaction/all")
    public MessageResult findTransaction(@SessionAttribute(SESSION_MEMBER) AuthMember member, int pageNo, int pageSize,
                                         @RequestParam(value = "startTime",required = false)  String startTime,
                                         @RequestParam(value = "endTime",required = false)  String endTime,
                                         @RequestParam(value = "symbol",required = false)  String symbol,
                                         @RequestParam(value = "type",required = false)  String type) throws ParseException {
        if (pageNo < 1 || pageNo > 100 || pageSize < 1 || pageSize > 200) return MessageResult.error(400, "Invalid page");
        MessageResult mr = new MessageResult();
        TransactionType transactionType = null;
        if (type != null && !type.isEmpty()) {
            try {
                transactionType = TransactionType.valueOfOrdinal(Integer.parseInt(type));
            } catch (IllegalArgumentException invalid) {
                return MessageResult.error(400, "Invalid transaction type");
            }
            if (transactionType == null) return MessageResult.error(400, "Invalid transaction type");
        }
        mr.setCode(0);
        mr.setMessage("success");
        mr.setData(transactionService.queryByMember(member.getId(), pageNo, pageSize, transactionType, startTime, endTime,symbol));
        return mr;
    }

    @RequestMapping("transfers")
    public MessageResult recentTransfers(@SessionAttribute(SESSION_MEMBER) AuthMember member) {
        java.text.SimpleDateFormat time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        time.setTimeZone(java.util.TimeZone.getTimeZone("GMT+8"));
        List<JSONObject> rows = new java.util.ArrayList<>();
        for (WalletTransRecord transfer : walletTransRecordService.recentForMember(member.getId())) {
            if (!"USDT".equals(transfer.getUnit()) || transfer.getCreateTime() == null || transfer.getAmount() == null
                    || !((transfer.getSource() == WalletType.SPOT && transfer.getTarget() == WalletType.SWAP)
                         || (transfer.getSource() == WalletType.SWAP && transfer.getTarget() == WalletType.SPOT))) continue;
            JSONObject row = new JSONObject();
            row.put("id", transfer.getId());
            row.put("amount", transfer.getAmount());
            row.put("createTime", time.format(transfer.getCreateTime()));
            row.put("from", transfer.getSource().name());
            row.put("to", transfer.getTarget().name());
            row.put("symbol", transfer.getUnit());
            rows.add(row);
        }
        MessageResult result = MessageResult.success("success");
        result.setData(rows);
        return result;
    }
}

package com.rasio.swap.trading.controller;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import com.rasio.swap.trading.service.SwapFundsService;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.WalletType;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;

import com.rasio.shared.entity.transform.AuthMember;

import com.rasio.shared.util.MarketRates;
import com.rasio.shared.util.MessageResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

@Slf4j
@RestController
@RequestMapping("/wallet")
public class MemberContractWalletController {
    @Autowired
    private MemberContractWalletService memberContractWalletService;

    @Autowired
    private MemberWalletService walletService;
    @Autowired
    private LocaleMessageSourceService msService;

    @Autowired
    private MemberService memberService;
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private ContractCoinService contractCoinService;

    @Autowired
    private SwapFundsService swapFundsService;

    @Autowired
    private SharedUsdtFuturesService sharedUsdtFuturesService;

    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory; // Factory mesin kontrak

    @Autowired
    private ContractOrderEntrustService contractOrderEntrustService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    /**
     * Cari semua akun kontrak
     *
     * @param authMember
     * @return
     */
    @RequestMapping("list")
    public MessageResult getWalletList(@SessionAttribute(SESSION_MEMBER) AuthMember authMember) {
        Member member = memberService.findOne(authMember.getId());
        if(member == null) {
            return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        }
        List<MemberContractWallet> list = memberContractWalletService.findAllByMemberId(authMember.getId());
        if(list == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }
        if (sharedUsdtFuturesService.missingPositionWallets(list)) {
            try {
                sharedUsdtFuturesService.ensurePositionWallets(authMember.getId());
            } catch (SwapFundsService.FundsException e) {
                return OrderController.pooledError(msService, e);
            }
            list = memberContractWalletService.findAllByMemberId(authMember.getId());
        }

        BigDecimal rate = list.isEmpty() ? null : MarketRates.read(restTemplate, "usdt-idr");

        // Hitung ekuitas akun
        for (MemberContractWallet wallet : list) {
            if (sharedUsdtFuturesService.handles(wallet.getContractCoin())) {
                sharedUsdtFuturesService.applyPositionQuote(wallet);
            } else if (contractCoinMatchFactory.getContractCoinMatch(wallet.getContractCoin().getSymbol()) != null) {
                BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(wallet.getContractCoin().getSymbol()).getNowPrice();
                // Hitung ekuitas kontrak berjaminan USDT (posisi long + posisi short)
                BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO;
                // Rumus posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
                if (wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
                    usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(currentPrice.divide(wallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_HALF_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber()));
                }

                // Rumus posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
                if (wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
                    usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(BigDecimal.ONE.subtract(currentPrice.divide(wallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_HALF_DOWN)).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber()));
                }

                wallet.setUsdtTotalProfitAndLoss(usdtTotalProfitAndLoss);
                wallet.getContractCoin().setCurrentPrice(currentPrice);
            }
            wallet.getContractCoin().setUsdtIdrRate(rate);
            wallet.getContractCoin().setName(wallet.getContractCoin().getCoinSymbol() + " " + msService.getMessage("SWAP_NAME"));
        }

        MessageResult result = MessageResult.success("success");
        result.setData(list);
        return result;
    }

    /**
     * Ambil informasi dompet pengguna untuk aset kontrak tertentu
     * @param authMember
     * @return
     */
    @RequestMapping("detail")
    public MessageResult getContractWallet(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, Long contractCoinId) {
        ContractCoin coin = contractCoinService.findOne(contractCoinId);
        if(coin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        Member member = memberService.findOne(authMember.getId());
        if(member == null) {
            return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        }
        MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), coin);
        if(wallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }

        if (sharedUsdtFuturesService.handles(coin)) {
            sharedUsdtFuturesService.applyPositionQuote(wallet);
            return MessageResult.getSuccessInstance("success", wallet);
        }
        // Hitung ekuitas akun
        BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(coin.getSymbol()).getNowPrice();

        // Hitung ekuitas kontrak berjaminan USDT (posisi long + posisi short)
        BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO;
        // Rumus posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
        if(wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
            usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(currentPrice.divide(wallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_HALF_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber()));
        }
        // Rumus posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
        if(wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
            usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(BigDecimal.ONE.subtract(currentPrice.divide(wallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_HALF_DOWN)).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber()));
        }

        wallet.setUsdtTotalProfitAndLoss(usdtTotalProfitAndLoss);
        wallet.getContractCoin().setCurrentPrice(currentPrice);

        MessageResult result = MessageResult.success("success");
        result.setData(wallet);
        return result;
    }

    @PostMapping("usdt-account")
    public MessageResult usdtAccount(@SessionAttribute(SESSION_MEMBER) AuthMember authMember) {
        if (!sharedUsdtFuturesService.isEnabled()) {
            return MessageResult.getSuccessInstance("success", Collections.singletonMap("enabled", false));
        }
        try {
            Map<String, Object> account = sharedUsdtFuturesService.account(authMember.getId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("enabled", true);
            data.put("balance", decimalString(account.get("balance")));
            data.put("reserved", decimalString(account.get("reserved")));
            data.put("available", decimalString(account.get("available")));
            if (account.containsKey("deficit")) data.put("deficit", decimalString(account.get("deficit")));
            return MessageResult.getSuccessInstance("success", data);
        } catch (SwapFundsService.FundsException e) {
            return OrderController.pooledError(msService, e);
        }
    }

    private static String decimalString(Object value) {
        if (value == null) return null;
        return value instanceof BigDecimal ? ((BigDecimal) value).toPlainString() : value.toString();
    }

    /**
     * Transfer dana
     * @param member
     * @param unit
     * @param from
     * @param to
     * @param amount
     * @return
     */
    /** Contract wallet columns are decimal(18,8): more decimals would be truncated by MySQL. */
    static final int MAX_TRANSFER_SCALE = 8;

    @RequestMapping("trans")
    public MessageResult transWallet(@SessionAttribute(SESSION_MEMBER) AuthMember member,
                                     @RequestParam(value = "unit") String unit,// Satuan aset yang ditransfer
                                     @RequestParam(value = "from") WalletType from,// Jenis dompet asal transfer
                                     @RequestParam(value = "to") WalletType to,// Jenis dompet tujuan transfer
                                     @RequestParam(value = "fromWalletId", required = false) Long fromWalletId,// ID dompet asal transfer
                                     @RequestParam(value = "toWalletId", required = false) Long toWalletId,// ID dompet tujuan transfer
                                     @RequestParam(value = "amount") BigDecimal amount// Jumlah yang ditransfer
    ) {
        Member member1 = memberService.findOne(member.getId());
        if(member1 == null) {
            return MessageResult.error(msService.getMessage("REQUEST_OF_ILLEGAL"));
        }
        // only USDT moves exist; a non-USDT request used to write a transfer record without moving anything
        if(!"USDT".equals(unit)) {
            return MessageResult.error(msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        if(amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > MAX_TRANSFER_SCALE) {
            return MessageResult.error(msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        boolean toSwap = from == WalletType.SPOT && to == WalletType.SWAP;
        if(!toSwap && !(from == WalletType.SWAP && to == WalletType.SPOT)) {
            return MessageResult.error(msService.getMessage("NO_IN_OUT_WALLET"));
        }
        boolean pooled = fromWalletId == null && toWalletId == null;
        if (pooled && !sharedUsdtFuturesService.isEnabled()) return MessageResult.error(msService.getMessage("NO_IN_OUT_WALLET"));
        MemberWallet spot = walletService.findByCoinUnitAndMemberId(unit, member.getId());
        if (spot == null || spot.getId() == null) return MessageResult.error(msService.getMessage("NO_IN_OUT_WALLET"));
        if (pooled) {
            try {
                sharedUsdtFuturesService.transfer(member.getId(), spot.getId(), toSwap, amount);
                return MessageResult.success();
            } catch (SwapFundsService.FundsException e) {
                return OrderController.pooledError(msService, e);
            }
        }
        Long contractWalletId = toSwap ? toWalletId : fromWalletId;
        MemberContractWallet contract = contractWalletId == null ? null : memberContractWalletService.findOne(contractWalletId);
        // a foreign wallet gets the same answer as a missing one: the response must not reveal that it exists
        if (contract == null || contract.getMemberId() == null || contract.getMemberId() != member.getId()
                || sharedUsdtFuturesService.handles(contract.getContractCoin())) {
            return MessageResult.error(msService.getMessage("NO_IN_OUT_WALLET"));
        }
        if (toSwap && (contract.getContractCoin().getEnable() != 1 || contract.getContractCoin().getExchangeable() != 1)) {
            return MessageResult.error(msService.getMessage("COIN_FORBIDDEN"));
        }
        try {
            if(toSwap) {
                swapFundsService.spotToSwap(member.getId(), spot.getId(), contract.getId(), amount);
            } else {
                swapFundsService.swapToSpot(member.getId(), contract.getId(), spot.getId(), amount);
            }
        } catch (SwapFundsService.FundsException e) {
            return MessageResult.error(msService.getMessage(e.getMessage()));
        }
        // committed: let the engine refresh its cached copy
        JSONObject jsonObj = new JSONObject();
        jsonObj.put("symbol", contract.getContractCoin().getSymbol());
        jsonObj.put("walletId", contract.getId());
        kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));
        return MessageResult.success();
    }

    @RequestMapping("all")
    public MessageResult getContractWallet(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, String symbol) {
        List<MemberContractWallet> list = contractCoinMatchFactory.getContractCoinMatch(symbol).getMemberContractWalletList();
        MessageResult result = MessageResult.success("success");
        result.setData(list);
        return result;
    }

}

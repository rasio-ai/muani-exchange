package com.rasio.swap.trading.consumer;

import com.alibaba.druid.util.StringUtils;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class MemberConsumer {
    private Logger logger = LoggerFactory.getLogger(MemberConsumer.class);

    @Autowired
    private MemberContractWalletService memberContractWalletService;

    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory; // Factory mesin kontrak

    @Autowired
    private ContractCoinService contractCoinService;
    @Autowired
    private SharedUsdtFuturesService sharedUsdtFuturesService;

    /**
     * Pendaftaran pengguna berhasil, buat akun kontrak (pesan ini dikirim dari Ucenter)
     * @param content
     */
    @KafkaListener(topics = {"member-register-swap"})
    public void handle(String content) {
        logger.info("handle member-register,data={}", content);
        if (StringUtils.isEmpty(content)) {
            return;
        }
        JSONObject json = JSON.parseObject(content);
        if(json == null) {
            return ;
        }
        Long memberId = json.getLong("uid");
        if (memberId == null || memberId <= 0) return;
        if (sharedUsdtFuturesService.isEnabled()) sharedUsdtFuturesService.ensurePositionWallets(memberId);
        for (ContractCoin coin : contractCoinService.findAll()) {
            if (!sharedUsdtFuturesService.handles(coin)) memberContractWalletService.save(newWallet(memberId, coin));
        }
    }

    /** The empty wallet row a member gets for one contract (FIXED, 10x). Also used when an open finds none. */
    public static MemberContractWallet newWallet(Long memberId, ContractCoin coin) {
        MemberContractWallet wallet = new MemberContractWallet();
        wallet.setUsdtPattern(ContractOrderPattern.FIXED);
        wallet.setUsdtBuyPosition(BigDecimal.ZERO);
        wallet.setUsdtTotalProfitAndLoss(BigDecimal.ZERO);
        wallet.setCoinBalance(BigDecimal.ZERO);
        wallet.setCoinBuyLeverage(BigDecimal.TEN); // Kontrak dengan leverage 10x
        wallet.setCoinBuyPosition(BigDecimal.ZERO);
        wallet.setCoinBuyPrice(BigDecimal.ZERO);
        wallet.setCoinBuyPrincipalAmount(BigDecimal.ZERO);
        wallet.setCoinFrozenBalance(BigDecimal.ZERO);
        wallet.setCoinFrozenBuyPosition(BigDecimal.ZERO);
        wallet.setCoinFrozenSellPosition(BigDecimal.ZERO);
        wallet.setCoinPattern(ContractOrderPattern.FIXED);
        wallet.setCoinSellLeverage(BigDecimal.TEN);
        wallet.setCoinSellPosition(BigDecimal.ZERO);
        wallet.setCoinSellPrice(BigDecimal.ZERO);
        wallet.setCoinSellPrincipalAmount(BigDecimal.ZERO);
        wallet.setCoinShareNumber(coin.getShareNumber());
        wallet.setCoinTotalProfitAndLoss(BigDecimal.ZERO);
        wallet.setContractCoin(coin);
        wallet.setMemberId(memberId);
        wallet.setUsdtBalance(BigDecimal.ZERO);
        wallet.setUsdtBuyLeverage(BigDecimal.TEN);
        wallet.setUsdtBuyPrice(BigDecimal.ZERO);
        wallet.setUsdtBuyPrincipalAmount(BigDecimal.ZERO);
        wallet.setUsdtFrozenBalance(BigDecimal.ZERO);
        wallet.setUsdtFrozenBuyPosition(BigDecimal.ZERO);
        wallet.setUsdtFrozenSellPosition(BigDecimal.ZERO);
        wallet.setUsdtSellLeverage(BigDecimal.TEN);
        wallet.setUsdtSellPosition(BigDecimal.ZERO);
        wallet.setUsdtSellPrice(BigDecimal.ZERO);
        wallet.setUsdtSellPrincipalAmount(BigDecimal.ZERO);
        wallet.setUsdtShareNumber(coin.getShareNumber());
        return wallet;
    }

    @KafkaListener(topics = {"member-wallet-change"})
    public void memberPatternModify(String content) {
        logger.info("handle member-wallet-change={}", content);
        if (StringUtils.isEmpty(content)) {
            return;
        }
        JSONObject json = JSON.parseObject(content);
        if (json == null) {
            return;
        }
        // Perbarui informasi dasar posisi pengguna (posisi, kontrak, dan sebagainya)
        String symbol = json.getString("symbol");
        if (symbol == null) return;
        ContractCoinMatch match = contractCoinMatchFactory.getContractCoinMatch(symbol);
        if (match != null) match.memberWalletChange(json.getLong("walletId"));
    }

}

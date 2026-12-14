package com.rasio.swap.trading.consumer;

import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.trading.service.ContractMarketService;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import com.rasio.swap.trading.service.SwapFundsService;

import com.alibaba.druid.util.StringUtils;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.trading.feed.VenueFeeds;
import com.rasio.swap.trading.handler.MongoMarketHandler;
import com.rasio.swap.trading.handler.WebsocketMarketHandler;
import com.rasio.swap.trading.job.ExchangePushJob;
import com.rasio.swap.trading.job.KLineSyncJob;

import com.rasio.swap.trading.util.WebSocketConnectionManage;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.ParseException;
import java.util.List;

@Slf4j
@Component
public class MatchConsumer {
    @Autowired
    private KafkaTemplate<String,String> kafkaTemplate;

    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory; // Factory mesin kontrak

    @Autowired
    private ContractCoinService contractCoinService;

    @Autowired
    private ContractMarketService marketService;

    @Autowired
    private ExchangePushJob exchangePushJob;

    @Autowired
    private ContractOrderEntrustService contractOrderEntrusdtService;

    @Autowired
    private MemberTransactionService memberTransactionService;
    @Autowired
    private MemberContractWalletService memberContractWalletService;
    @Autowired
    private SwapFundsService swapFundsService;
    @Autowired
    private SharedUsdtFuturesService sharedUsdtFuturesService;
    @Autowired
    private MemberWalletService memberWalletService;


    @Autowired
    MongoMarketHandler mongoMarketHandler;

    @Autowired
    WebsocketMarketHandler wsHandler;


    @Autowired
    private VenueFeeds venueFeeds;

    /**
     * Buka posisi
     * @param records
     */
    @KafkaListener(topics = "swap-order-open",containerFactory = "kafkaListenerContainerFactory")
    public void onOrderOpenSubmitted(List<ConsumerRecord<String, String>> records){
        for (int i = 0; i < records.size(); i++) {
            ConsumerRecord<String, String> record = records.get(i);
            log.info("[Buka posisi] Order diterima >> topic={},value={},size={}", record.topic(), record.value(), records.size());
            ContractOrderEntrust order = JSON.parseObject(record.value(), ContractOrderEntrust.class);
            if (order == null) {
                log.info("Gagal membaca order pembukaan posisi");
                return;
            }
            // Tambahkan ke mesin pemrosesan
            try {
                ContractCoinMatch match = matcher(order.getSymbol());
                if (match != null) match.trade(order);
            } catch (ParseException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Tutup posisi
     * @param records
     */
    @KafkaListener(topics = "swap-order-close",containerFactory = "kafkaListenerContainerFactory")
    public void onOrderCloseSubmitted(List<ConsumerRecord<String, String>> records){
        for (int i = 0; i < records.size(); i++) {
            ConsumerRecord<String, String> record = records.get(i);
            log.info("[Tutup posisi] Order diterima >> topic={},value={},size={}", record.topic(), record.value(), records.size());
            ContractOrderEntrust order = JSON.parseObject(record.value(), ContractOrderEntrust.class);
            if (order == null) {
                log.info("Gagal membaca order penutupan posisi");
                return;
            }
            // Tambahkan ke mesin pemrosesan
            try {
                ContractCoinMatch match = matcher(order.getSymbol());
                if (match != null) match.trade(order);
            } catch (ParseException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Batalkan order
     * @param records
     */
    @KafkaListener(topics = "swap-order-cancel",containerFactory = "kafkaListenerContainerFactory")
    public void onOrderEntrustCancel(List<ConsumerRecord<String, String>> records){
        for (int i = 0; i < records.size(); i++) {
            ConsumerRecord<String, String> record = records.get(i);
            log.info("[Pembatalan order] Permintaan diterima >> topic={},value={},size={}", record.topic(), record.value(), records.size());
            ContractOrderEntrust order = JSON.parseObject(record.value(), ContractOrderEntrust.class);
            if (order == null) {
                log.info("Gagal membaca permintaan pembatalan order");
                return;
            }
            // Tambahkan ke mesin pemrosesan
            ContractCoinMatch match = matcher(order.getSymbol());
            if (match == null) continue;
            if (match.usesSharedUsdt()) {
                // Existing admin/agent cancel producers. Never trust a snapshot of the order or its holds.
                if (order.getId() == null || order.getMemberId() == null || order.getMemberId() <= 0) continue;
                try {
                    sharedUsdtFuturesService.cancel(order.getMemberId(), order.getId());
                } catch (SwapFundsService.FundsException e) {
                    if (!"DELEGATE_STATUS_ERROR".equals(e.getMessage())) throw e;
                }
            } else match.cancelContractOrderEntrust(order, false);
        }
    }

    /**
     * Perbarui informasi pasangan perdagangan kontrak
     * @param content
     */
    @KafkaListener(topics = {"update-contract-coin"})
    public void onUpdateContractCoin(String content) {
        if (StringUtils.isEmpty(content)) {
            return;
        }
        JSONObject json = JSON.parseObject(content);
        if (json == null) {
            return;
        }
        Long contractCoinId = json.getLong("cid");

        ContractCoin coin = contractCoinService.findOne(contractCoinId);
        if (coin != null) {
            ContractCoinMatch match = matcher(coin.getSymbol());
            if (match != null) match.updateContractCoin(coin);
        }
    }

    /**
     * Tambahkan pasangan perdagangan kontrak baru
     * @param content
     */
    @KafkaListener(topics = {"add-contract-coin"})
    public void onAddContractCoin(String content) {
        if (StringUtils.isEmpty(content)) {
            return;
        }
        JSONObject json = JSON.parseObject(content);
        if (json == null) {
            return;
        }
        Long contractCoinId = json.getLong("id");

        ContractCoin coin = contractCoinService.findOne(contractCoinId);
        if (coin != null && !contractCoinMatchFactory.containsContractCoinMatch(coin.getSymbol())) {
            if (sharedUsdtFuturesService.handles(coin)) venueFeeds.requirePooledMarkRoute(coin.getSymbol());
            // Tambahkan mesin
            ContractCoinMatch match = new ContractCoinMatch(coin.getSymbol());
            match.setContractCoinService(contractCoinService);
            match.setContractOrderEntrustService(contractOrderEntrusdtService);
            match.setMemberTransactionService(memberTransactionService);
            match.setMemberContractWalletService(memberContractWalletService);
            match.setSwapFundsService(swapFundsService);
            match.setSharedUsdtFuturesService(sharedUsdtFuturesService);
            match.setMemberWalletService(memberWalletService);
            match.addHandler(mongoMarketHandler);
            match.addHandler(wsHandler);
            match.setExchangePushJob(exchangePushJob);
            match.setStaleAfterMs(venueFeeds.getStaleMs());
            match.run();
            contractCoinMatchFactory.addContractCoinMatch(coin.getSymbol(), match);

            // Sinkronisasi data pasar (subNewCoin melewati kontrak yang diarahkan ke platform perdagangan lain; kontrak tersebut memerlukan entri tm.feed.* dan mulai ulang)
            if (WebSocketConnectionManage.getWebSocket() != null) {
                WebSocketConnectionManage.getWebSocket().subNewCoin(coin.getSymbol());
            }
        }
    }

    /**
     * Likuidasi tertarget... dasar penjahat
     * Berikan satu simbol pasangan perdagangan dan satu harga
     * @param content
     */
    @KafkaListener(topics = {"swap-blast"})
    public void triggerPrice(String content) {
        if (StringUtils.isEmpty(content)) {
            return;
        }
        JSONObject json = JSON.parseObject(content);
        if (json == null) {
            return;
        }
        String symbol = json.getString("symbol");
        BigDecimal price = json.getBigDecimal("price");
        ContractCoinMatch match = matcher(symbol);
        if (match != null) match.refreshBlastPrice(price);
    }

    private ContractCoinMatch matcher(String symbol) {
        ContractCoinMatch match = symbol == null ? null : contractCoinMatchFactory.getContractCoinMatch(symbol);
        if (match == null) log.warn("No Swap matcher for {}", symbol);
        return match;
    }
}

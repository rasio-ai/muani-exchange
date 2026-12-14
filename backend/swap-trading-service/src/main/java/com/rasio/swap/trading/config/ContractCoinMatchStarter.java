package com.rasio.swap.trading.config;

import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.trading.service.ContractMarketService;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import com.rasio.swap.trading.service.SwapFundsService;

import com.rasio.swap.trading.client.Client;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.trading.handler.MongoMarketHandler;
import com.rasio.swap.trading.handler.WebsocketMarketHandler;
import com.rasio.swap.trading.job.ExchangePushJob;

import com.rasio.swap.trading.feed.VenueFeeds;
import com.rasio.swap.trading.socket.client.WsClientHuobi;
import com.rasio.swap.trading.util.WebSocketConnectionManage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class ContractCoinMatchStarter implements ApplicationListener<ContextRefreshedEvent> {

    private Logger log = LoggerFactory.getLogger(ContractCoinMatchStarter.class);

    @Autowired
    private Client client;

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
    private ContractCoinMatchFactory factory;

    @Autowired
    private VenueFeeds venueFeeds;
    @Autowired
    private KafkaListenerEndpointRegistry kafkaListeners;
    private final AtomicBoolean started = new AtomicBoolean();
    @Value("${tm.feed.htx-legacy.enabled:true}")
    private boolean legacyHtxEnabled = true;

    @Override
    public void onApplicationEvent(ContextRefreshedEvent contextRefreshedEvent) {
        if (!started.compareAndSet(false, true)) return;
        log.info("=================== Inisialisasi layanan kontrak ===================");
        List<ContractCoin> contractCoinList = contractCoinService.findAllEnabled();
        if (sharedUsdtFuturesService.isEnabled()) {
            List<ContractCoin> listed = contractCoinService.findAll();
            if (listed.stream().filter(sharedUsdtFuturesService::handles).count() != 4) {
                throw new IllegalStateException("USDT Futures cutover: four pooled matchers required");
            }
            // Even a delisted contract needs marks to settle existing exposure.
            contractCoinList = new java.util.ArrayList<>(contractCoinList);
            for (ContractCoin coin : listed) if (coin.getEnable() != 1 && sharedUsdtFuturesService.handles(coin)) contractCoinList.add(coin);
        }

        for(ContractCoin coin : contractCoinList) {
            if (sharedUsdtFuturesService.handles(coin)) venueFeeds.requirePooledMarkRoute(coin.getSymbol());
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
            if (sharedUsdtFuturesService.handles(coin) && !match.usesSharedUsdt()) {
                throw new IllegalStateException("USDT Futures cutover: wrong matcher for " + coin.getSymbol());
            }
            factory.addContractCoinMatch(coin.getSymbol(), match);
        }

        log.info("========== Jumlah pasangan perdagangan: {}", factory.getMatchMap().size());

        // Atur WebSocket
        WebSocketConnectionManage.setClient(client);

        if (legacyHtxEnabled) {
            WsClientHuobi w = new WsClientHuobi(factory);
            w.setContractCoinService(contractCoinService);
            w.setContractMarketService(marketService);
            w.setExchangePushJob(exchangePushJob);
            w.setSkip(venueFeeds.routedContracts());
            w.run();
        }

        venueFeeds.start(); // no-op when tm.feed.* are empty
        kafkaListeners.getListenerContainers().forEach(container -> container.start());
    }

    @PreDestroy
    void stopPooledSweeps() {
        factory.getMatchMap().values().forEach(ContractCoinMatch::stopPooledSweep);
    }
}

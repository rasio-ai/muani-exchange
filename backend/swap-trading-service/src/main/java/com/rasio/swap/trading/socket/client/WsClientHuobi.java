package com.rasio.swap.trading.socket.client;

import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.trading.job.ExchangePushJob;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.trading.service.ContractMarketService;
import com.rasio.swap.trading.socket.ws.WebSocketHuobi;
import com.rasio.swap.trading.util.WebSocketConnectionManage;
import org.apache.http.annotation.Contract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

public class WsClientHuobi {

    private ContractCoinService contractCoinService;

    private ContractMarketService marketService;

    private ExchangePushJob exchangePushJob;

    private ContractCoinMatchFactory matchFactory;

    private java.util.Set<String> skip = java.util.Collections.emptySet(); // tradfi1: contracts fed by another venue

    public WsClientHuobi(ContractCoinMatchFactory factory) {
        this.matchFactory = factory;
    }

    public void run() {

        List<ContractCoin> contractCoinList = contractCoinService.findAll();

        try {
            // Alamat yang tidak diblokir di Tiongkok/wss://api.huobi.pro/ws   ws://api.huobi.br.com:443/ws  wss://api.huobiasia.vip/ws
            URI uri = new URI("wss://api.huobi.pro/ws");
            WebSocketHuobi ws = new WebSocketHuobi(uri, matchFactory, marketService, exchangePushJob);
            ws.setSkip(skip);

            WebSocketConnectionManage.setWebSocket(ws);
            WebSocketConnectionManage.getClient().connect(ws);

        } catch (URISyntaxException e) {
            e.printStackTrace();
        }
    }

    public void setContractCoinService(ContractCoinService service) {
        this.contractCoinService = service;
    }
    public void setContractMarketService(ContractMarketService service) { this.marketService = service; }
    public void setExchangePushJob(ExchangePushJob pushJob) { this.exchangePushJob = pushJob; }
    public void setSkip(java.util.Set<String> skip) { this.skip = skip; }
}

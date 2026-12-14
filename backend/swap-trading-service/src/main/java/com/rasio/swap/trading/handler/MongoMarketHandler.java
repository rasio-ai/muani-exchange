package com.rasio.swap.trading.handler;

import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MongoMarketHandler implements MarketHandler {
    @Autowired
    private MongoTemplate mongoTemplate;

    @Override
    public void handleTrade(String symbol, CoinThumb thumb) {
        // Ambil data pasar Huobi tanpa perlu menyimpannya
    }

    @Override
    public void handleTrades(String symbol, List<ContractTrade> contractTrades, CoinThumb thumb) {
        // Ambil data pasar Huobi tanpa perlu menyimpannya
    }

    @Override
    public void handleKLine(String symbol, KLine kLine) {
        // Ambil data pasar Huobi tanpa perlu menyimpannya
    }
}

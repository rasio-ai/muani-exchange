package com.rasio.market.job;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import com.alibaba.fastjson.JSON;
import com.rasio.market.component.CoinExchangeRate;
import com.rasio.exchange.core.entity.ExchangeCoin;
import com.rasio.market.handler.MongoMarketHandler;
import com.rasio.market.handler.WebsocketMarketHandler;
import com.rasio.market.processor.CoinProcessor;
import com.rasio.market.processor.CoinProcessorFactory;
import com.rasio.market.processor.DefaultCoinProcessor;
import com.rasio.exchange.core.service.ExchangeCoinService;
import com.rasio.market.service.MarketService;

import lombok.extern.slf4j.Slf4j;

/**
 * Sinkronkan otomatis pasangan perdagangan di pusat pencocokan Exchange
 *
 */
@Component
@Slf4j
public class CoinProcessorJob {
	@Autowired
    private CoinProcessorFactory processorFactory;
    @Autowired
    private ExchangeCoinService coinService;
    
    @Autowired
    private RestTemplate restTemplate;
    
    @Autowired
    MongoMarketHandler mongoMarketHandler;
    
    @Autowired
    WebsocketMarketHandler wsHandler;
    
    
    @Autowired
    MarketService marketService;
    
    @Autowired
    CoinExchangeRate exchangeRate;
    
    
    /**
     * Pengatur waktu 1 menit, dijalankan setiap 1 menit
     */
    @Scheduled(cron = "0 */1 * * * ?")
    public void synchronizeExchangeCenter(){
    	log.info("========CoinProcessorJob========synchronize the exchange coinpairs");
    	// Ambil aset yang didukung pusat pencocokan
    	String serviceName = "SERVICE-EXCHANGE-TRADE";
        String url = "http://" + serviceName + "/monitor/engines";
        ResponseEntity<HashMap> resultStr = restTemplate.getForEntity(url, HashMap.class);
        Map<String, Integer> exchangeCenterCoins = (HashMap<String, Integer>)resultStr.getBody();
        log.info("========CoinProcessorJob========now exchange support coins:{}", JSON.toJSONString(exchangeCenterCoins));
        Map<String, CoinProcessor> processorMap = processorFactory.getProcessorMap();

        log.info("========CoinProcessorJob========now market support coins");

        // Periksa apakah aset yang ada di pusat pencocokan juga ada di market
        for (Map.Entry<String, Integer> coin : exchangeCenterCoins.entrySet()) {
        	String symbol = coin.getKey();
        	Integer status = coin.getValue();
        	// Periksa apakah sudah ada pemroses untuk aset ini
        	if(processorMap.containsKey(symbol)) {
        		CoinProcessor temProcessor = processorMap.get(symbol);
        		if(status.intValue() == 1) {
        			// Jika pencocokan aktif, market harus mulai memproses candlestick
        			if(temProcessor.isStopKline()) {
        				temProcessor.setIsStopKLine(false);
        				log.info("[Start] " + symbol + " will start generate KLine.");
        			}
        		}else if(status.intValue() == 2) {
        			// Jika pencocokan berhenti, market harus berhenti memproses candlestick
        			if(!temProcessor.isStopKline()) {
        				log.info("[Stop]" + symbol + " will stop generate KLine.");
        				temProcessor.setIsStopKLine(true);
        			}
        		}
        		continue;
        	}
        	
        	// Periksa apakah aset ini ada di basis data
        	ExchangeCoin focusCoin = coinService.findBySymbol(symbol);
        	if(focusCoin == null) {
        		continue;
        	}

        	log.info("============[Start]initialized New CoinProcessor(" + symbol + ") start=====================");
        	// Buat Processor baru
        	CoinProcessor processor = new DefaultCoinProcessor(symbol, focusCoin.getBaseSymbol());
            processor.addHandler(mongoMarketHandler);
            processor.addHandler(wsHandler);
            processor.setMarketService(marketService);
            processor.setExchangeRate(exchangeRate);
            processor.initializeThumb();
            processor.initializeUsdRate();
            processor.setIsHalt(false);
            
            if(status.intValue() == 2) {
            	processor.setIsStopKLine(true);
            }
            processorFactory.addProcessor(symbol, processor);
            
            log.info("============[End]initialized  New CoinProcessor(" + symbol + ") end=====================");
        }
    }
}

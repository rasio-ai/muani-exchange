package com.rasio.market.job;

import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.TradePlate;
import com.rasio.exchange.core.entity.TradePlateItem;

import com.alibaba.fastjson.JSON;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Slf4j
@Component
public class ExchangePushJob {
    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    private Map<String,List<ExchangeTrade>> tradesQueue = new HashMap<>();
    private Map<String,List<TradePlate>> plateQueue = new HashMap<>();
    private Map<String,List<CoinThumb>> thumbQueue = new HashMap<>();

    private Random rand = new Random();
    private Map<String, TradePlate> plateLastBuy = new HashMap<>(); // Order book yang terakhir dikirim, disimpan khusus untuk pengiriman data simulasi
    private Map<String, TradePlate> plateLastSell = new HashMap<>(); // Order book yang terakhir dikirim, disimpan khusus untuk pengiriman data simulasi

    public void addTrades(String symbol, List<ExchangeTrade> trades){
        List<ExchangeTrade> list = tradesQueue.get(symbol);
        if(list == null){
            list = new ArrayList<>();
            tradesQueue.put(symbol,list);
        }
        synchronized (list) {
            list.addAll(trades);
        }
    }

    public void addPlates(String symbol, TradePlate plate){
        List<TradePlate> list = plateQueue.get(symbol);
        if(list == null){
            list = new ArrayList<>();
            plateQueue.put(symbol,list);
        }
        synchronized (list) {
            list.add(plate);
        }

        if(plate.getDirection() == ExchangeOrderDirection.BUY) {
            // Perbarui order book dengan data terbaru
            synchronized (plateLastBuy) {
                plateLastBuy.put(symbol, plate);
            }
        }
        if(plate.getDirection() == ExchangeOrderDirection.SELL) {
            // Perbarui order book dengan data terbaru
            synchronized (plateLastSell) {
                plateLastSell.put(symbol, plate);
            }
        }
    }

    public void addThumb(String symbol, CoinThumb thumb){
        List<CoinThumb> list = thumbQueue.get(symbol);
        if(list == null){
            list = new ArrayList<>();
            thumbQueue.put(symbol,list);
        }
        synchronized (list) {
            list.add(thumb);
        }
    }


    @Scheduled(fixedRate = 300)
    public void pushTrade(){
        Iterator<Map.Entry<String,List<ExchangeTrade>>> entryIterator = tradesQueue.entrySet().iterator();
        while (entryIterator.hasNext()){
            Map.Entry<String,List<ExchangeTrade>> entry =  entryIterator.next();
            String symbol = entry.getKey();
            List<ExchangeTrade> trades = entry.getValue();
            if(trades.size() > 0){
                synchronized (trades) {
                    messagingTemplate.convertAndSend("/topic/market/trade/" + symbol, trades);
                    trades.clear();
                }
            }
        }
    }

    @Scheduled(fixedDelay = 500)
    public void pushPlate(){
        Iterator<Map.Entry<String,List<TradePlate>>> entryIterator = plateQueue.entrySet().iterator();
        while (entryIterator.hasNext()){
            Map.Entry<String,List<TradePlate>> entry =  entryIterator.next();
            String symbol = entry.getKey();
            List<TradePlate> plates = entry.getValue();
            if(plates.size() > 0){
                boolean hasPushAskPlate = false;
                boolean hasPushBidPlate = false;
                synchronized (plates) {
                    for(TradePlate plate:plates) {
                        if(plate.getDirection() == ExchangeOrderDirection.BUY && !hasPushBidPlate) {
                            hasPushBidPlate = true;
                        }
                        else if(plate.getDirection() == ExchangeOrderDirection.SELL && !hasPushAskPlate){
                            hasPushAskPlate = true;
                        }
                        else {
                            continue;
                        }
                        //Kirim informasi order book melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-plate/" + symbol, plate.toJSON(24));
                        //Kirim informasi kedalaman melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-depth/" + symbol, plate.toJSON(50));
                        //Kirim melalui Netty

                    }

                    plates.clear();
                }
            }else{
                // Tetap kirim data meski order book tidak berubah agar perdagangan tampak aktif (data yang diambil bisa dari sisi beli atau sisi jual)
                TradePlate plateBuy = plateLastBuy.get(symbol);
                TradePlate plateSell = plateLastSell.get(symbol);
                if(plateBuy != null) {
                    // Ubah data order book secara acak, lalu kirim
                    List<TradePlateItem> list = plateBuy.getItems();
                    if(list.size() > 9) { // Nilainya cukup lebih besar dari seed bilangan acak; angka 4 di sini dipilih sembarang
                        int randInt = rand.nextInt(9);
                        list.get(randInt).setAmount(list.get(randInt).getAmount().multiply(BigDecimal.valueOf(0.5))); // Pilih satu entri secara acak, lalu tambahkan kuantitas order di order book sebesar 50%
                        if(randInt > 0 && randInt < list.size() - 1) { // Jika entri berada di tengah, harganya boleh diubah
                            // Gunakan titik tengah antara harga sebelum dan sesudahnya
                            list.get(randInt).setPrice(list.get(randInt - 1).getPrice().add(list.get(randInt + 1).getPrice()).divide(BigDecimal.valueOf(2), 8, RoundingMode.HALF_DOWN));
                        }
                        //Kirim informasi order book melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-plate/" + symbol, plateBuy.toJSON(24));
                        //Kirim informasi kedalaman melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-depth/" + symbol, plateBuy.toJSON(50));
                        //Kirim melalui Netty

                    }
                }
                if(plateSell != null) {
                    // Ubah data order book secara acak, lalu kirim
                    List<TradePlateItem> list = plateSell.getItems();
                    if(list.size() > 9) { // Nilainya cukup lebih besar dari seed bilangan acak; angka 4 di sini dipilih sembarang
                        int randInt = rand.nextInt(9);
                        list.get(randInt).setAmount(list.get(randInt).getAmount().multiply(BigDecimal.valueOf(0.5))); // Pilih satu entri secara acak, lalu tambahkan kuantitas order di order book sebesar 50%
                        if(randInt > 0 && randInt < list.size() - 1) { // Jika entri berada di tengah, harganya boleh diubah
                            // Gunakan titik tengah antara harga sebelum dan sesudahnya
                            list.get(randInt).setPrice(list.get(randInt - 1).getPrice().add(list.get(randInt + 1).getPrice()).divide(BigDecimal.valueOf(2), 8, RoundingMode.HALF_DOWN));
                        }
                        //Kirim informasi order book melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-plate/" + symbol, plateSell.toJSON(24));
                        //Kirim informasi kedalaman melalui WebSocket
                        messagingTemplate.convertAndSend("/topic/market/trade-depth/" + symbol, plateSell.toJSON(50));
                        //Kirim melalui Netty

                    }
                }
            }
        }
    }

    @Scheduled(fixedRate = 300)
    public void pushThumb(){
        Iterator<Map.Entry<String,List<CoinThumb>>> entryIterator = thumbQueue.entrySet().iterator();
        log.info("thumbQueue::::"+ JSON.toJSONString(thumbQueue));
        while (entryIterator.hasNext()){
            Map.Entry<String,List<CoinThumb>> entry =  entryIterator.next();
            String symbol = entry.getKey();
            List<CoinThumb> thumbs = entry.getValue();
            if(thumbs.size() > 0){
                synchronized (thumbs) {
                    messagingTemplate.convertAndSend("/topic/market/thumb",thumbs.get(thumbs.size() - 1));
                    thumbs.clear();
                }
            }
        }
    }
}

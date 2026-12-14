package com.rasio.swap.trading.job;

import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.feed.VenueFeeds;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.trading.service.ContractMarketService;
import com.rasio.shared.util.DateUtil;
import com.rasio.swap.trading.util.WebSocketConnectionManage;
import org.java_websocket.client.WebSocketClient;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class KLineSyncJob {

    private org.slf4j.Logger logger = LoggerFactory.getLogger(KLineSyncJob.class);

    @Autowired
    private ContractCoinMatchFactory matchFactory;

    @Autowired
    private ContractMarketService contractMarketService;

    @Autowired
    private VenueFeeds venueFeeds;

    public static String PERIOD[] ={ "1min", "5min", "15min", "30min", "60min","4hour", "1day", "1mon", "1week" };

    private List<CoinSyncItem> coinList = new ArrayList<CoinSyncItem>(); // Daftar pasangan perdagangan

    /**
     * Jalankan pemeriksaan setiap menit
     */
    @Scheduled(cron = "5 */1 * * * *")
    public void syncKLine(){

        // Daftar aset kosong (ukuran 0), atau jumlah aset di mesin pencocokan berbeda dari jumlah dalam daftar saat ini
        if(coinList.size() == 0 || coinList.size() != matchFactory.getMatchMap().size()) this.initCoinList();

        // Ambil waktu saat ini (detik)
        Long currentTime = DateUtil.getTimeMillis() / 1000;

        logger.info("Mulai pengambilan candlestick per menit [Start]");
        for(CoinSyncItem coinItem : coinList) {
            if (venueFeeds.isRouted(coinItem.getSymbol())) { // tradfi1: venue REST klines, never a Huobi `req`
                for (String period : PERIOD) {
                    long max = contractMarketService.findMaxTimestamp(coinItem.getSymbol(), period);
                    // same rule as below: a new bar can only have closed 2 periods after the open of the stored one
                    if (max != 0 && (currentTime - max) * 1000 < 2 * VenueFeeds.periodMs(period)) continue;
                    venueFeeds.reqKLines(coinItem.getSymbol(), period, max);
                }
                continue;
            }
            if (WebSocketConnectionManage.getWebSocket() == null) continue;
            for(String period : PERIOD) {
                long fromTime = contractMarketService.findMaxTimestamp(coinItem.getSymbol(), period);
                //long fromTime = coinItem.getLastPeriodTime(period) + 1; // +1 agar candlestick terakhir dari pengambilan sebelumnya tidak diambil lagi
                long timeGap = currentTime - fromTime;
                if(period.equals("1min") && timeGap >= 60 * 2) { // Lebih dari 1 menit
                    if(fromTime == 0) {
                        //logger.info("Pengambilan candlestick setiap menit[1min] ===> from == 0");
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        //logger.info("Pengambilan candlestick setiap menit[1min] ===> from != 0, timeGap: {}", timeGap);
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / 60) * 60 - 5;//timeGap - (timeGap % 60); // +10 detik agar candlestick dalam interval ini ikut diambil
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("5min") && timeGap >= 60 * 5 * 2) { // Lebih dari 5 menit
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 5 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / 300) * 300 - 5;//timeGap - (timeGap % (5 * 60));
                        //logger.info("Ambil candlestick 5 menit, From: {}, To: {}", fromTime, toTime);
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("15min") && timeGap >= (60 * 15 * 2)) { // Lebih dari 15 menit
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 15 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 15)) * 60 * 15 - 5;//timeGap - (timeGap % (15 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("30min") && timeGap >= (60 * 30 * 2)) { // Lebih dari 30 menit
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 30 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 30)) * 60 * 30 - 5;//timeGap - (timeGap % (30 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("60min") && timeGap >= (60 * 60 * 2)) { // Lebih dari 60 menit
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 60 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 60)) * 60 * 60 - 5;//timeGap - (timeGap % (60 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("4hour") && timeGap >= (60 * 60 * 4 * 2)) { // Lebih dari 4 jam
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 4 * 60 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 60 * 4)) * 60 * 60 * 4 - 5;//timeGap - (timeGap % (4 * 60 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("1day") && timeGap >= (60 * 60 * 24 * 2)) { // Lebih dari 24 jam
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 24 * 60 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 60 * 24)) * 60 * 60 * 24 - 5;//timeGap - (timeGap % (24 * 60 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("1week") && timeGap >= (60 * 60 * 24 * 7 * 2)) { // Lebih dari 24 jam
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 7 * 24 * 60 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 60 * 4 * 7)) * 60 * 60 * 4 * 7 - 5;//timeGap - (timeGap % (7 * 24 * 60 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime - 10);
                    }
                }

                if(period.equals("1mon") && timeGap >= (60 * 60 * 24 * 30 * 2)) { // Lebih dari 24 jam
                    if(fromTime == 0) {
                        // Inisialisasi candlestick dengan mengambil 600 candlestick terbaru
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 30 * 24 * 60 * 60 * 600, currentTime);
                        coinItem.setLastPeriodTime(period, currentTime);
                    }else{
                        // Di luar inisialisasi, ambil candlestick yang baru terbentuk
                        long toTime = fromTime + (timeGap / (60 * 60 * 4 * 30)) * 60 * 60 * 4 * 30 - 5;//timeGap - (timeGap % (30 * 24 * 60 * 60));
                        WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, fromTime, toTime);
                        coinItem.setLastPeriodTime(period, toTime);
                    }
                }
            }
        }
    }

    /**
     * Jalankan setiap 5 menit: periksa apakah ada pasangan perdagangan baru
     */
    @Scheduled(cron = "0 */5 * * * *")
    public void checkNewCoin(){

    }

    /**
     * Jalankan setiap jam: sinkronkan waktu pembaruan candlestick terakhir untuk setiap aset
     * Tujuan utamanya adalah mencegah job syncKLine
     */
    @Scheduled(cron = "0 0 */1 * * *")
    public void syncKLineTime() {
        for (CoinSyncItem coinItem : coinList) {
            for (String period : PERIOD) {
                long lastTime = contractMarketService.findMaxTimestamp(coinItem.getSymbol(), period);
                coinItem.setLastPeriodTime(period, lastTime);
            }
        }
    }

    private void initCoinList(){
        // Daftar belum tersedia (inisialisasi)
        if(coinList.size() == 0) {
            for(String symbol : this.matchFactory.getMatchMap().keySet()) {
                CoinSyncItem coinItem = new CoinSyncItem(PERIOD);
                coinItem.setSymbol(symbol);

                // Tetapkan waktu candlestick terakhir untuk setiap periode
                for(String period : PERIOD){
                    long lastTime = contractMarketService.findMaxTimestamp(symbol, period);
                    coinItem.setLastPeriodTime(period, lastTime);

                    if (lastTime == 0 && !venueFeeds.isRouted(symbol) && WebSocketConnectionManage.getWebSocket() != null) {
                        Long currentTime = DateUtil.getTimeMillis() / 1000;

                        if(period.equals("1min")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 60 * 600, currentTime);
                        if(period.equals("5min")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 5 * 60 * 600, currentTime);
                        if(period.equals("15min")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 15 * 60 * 600, currentTime);
                        if(period.equals("30min")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 30 * 60 * 600, currentTime);
                        if(period.equals("60min")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 60 * 60 * 600, currentTime);
                        if(period.equals("4hour")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 4 * 60 * 60 * 600, currentTime);
                        if(period.equals("1day")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 24 * 60 * 60 * 600, currentTime);
                        if(period.equals("1week")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 7 * 24 * 60 * 60 * 600, currentTime);
                        if(period.equals("1mon")) WebSocketConnectionManage.getWebSocket().reqKLineList(coinItem.getSymbol(), period, currentTime - 30 * 24 * 60 * 60 * 600, currentTime);

                        coinItem.setLastPeriodTime(period, currentTime);
                    }
                }
                logger.info("Menambahkan aset ke daftar sinkronisasi candlestick: {}", symbol);
                coinList.add(coinItem);
            }
        }else{
            for(String symbol : this.matchFactory.getMatchMap().keySet()) {
                boolean hasValue = false;
                for(CoinSyncItem item : coinList) {
                    if(item.getSymbol().equals(symbol)) {
                        hasValue = true;
                    }
                }
                if(!hasValue) {
                    CoinSyncItem cs = new CoinSyncItem(PERIOD);
                    cs.setSymbol(symbol);

                    // Tetapkan waktu candlestick terakhir untuk setiap periode
                    for(String p : PERIOD){
                        long lastTime = contractMarketService.findMaxTimestamp(symbol, p);
                        cs.setLastPeriodTime(p, lastTime);
                    }
                    logger.info("Menambahkan aset ke daftar sinkronisasi candlestick: {}", symbol);
                    coinList.add(cs);
                }
            }
        }
    }

    class CoinSyncItem{
        String symbol;
        Map<String, Long> lastUpdateTime;

        CoinSyncItem(String[] period){
            lastUpdateTime = new HashMap<String, Long>();
            for(String p : period) {
                lastUpdateTime.put(p, -1L);
            }
        }

        public String getSymbol() {
            return symbol;
        }
        public void setSymbol(String symbol) {
            this.symbol = symbol;
        }

        public void setLastPeriodTime(String period, Long time) {
            this.lastUpdateTime.put(period, time);
        }

        public Long getLastPeriodTime(String period) {
            return this.lastUpdateTime.get(period);
        }

    }
}

package com.rasio.swap.trading.socket.ws;

import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.core.entity.Poke;
import com.rasio.swap.core.entity.TradePlateItem;


import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;

import com.rasio.swap.trading.job.ExchangePushJob;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.trading.service.ContractMarketService;
import com.rasio.swap.trading.util.JSONUtils;
import com.rasio.swap.trading.util.WebSocketConnectionManage;
import com.rasio.swap.trading.util.ZipUtils;
import org.java_websocket.WebSocket;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.enums.ReadyState;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WebSocketHuobi extends WebSocketClient {

    private Logger logger = LoggerFactory.getLogger(WebSocketClient.class);
    private ArrayList<String> subCoinList = new ArrayList<String>();

    private ContractCoinMatchFactory matchFactory;
    private ContractMarketService marketService;
    private ExchangePushJob exchangePushJob;

    public static String DEPTH = "market.%s.depth.step0"; // Kedalaman order book
    public static String KLINE = "market.%s.kline.%s"; // Candlestick
    public static String DETAIL = "market.%s.detail"; // Ringkasan pasar (harga terbaru, volume perdagangan, dan lain-lain)
    public static String TRADE = "market.%s.trade.detail"; // Detail transaksi

    private double VOLUME_PERCENT = 0.13; // Persentase volume perdagangan Huobi

    // tradfi1: contracts fed by another venue (tm.feed.*). Never subscribed here, so HTX can never push e.g. its xautusdt
    // token into XAU/USDT. Empty (the default) = every engine is subscribed, as before.
    private Set<String> skip = Collections.emptySet();

    public void setSkip(Set<String> skip) { this.skip = skip; }

    public static String PERIOD[] = { "1min", "5min", "15min", "30min", "60min","4hour", "1day", "1mon", "1week" };

    public WebSocketHuobi(URI uri, ContractCoinMatchFactory matchFactory, ContractMarketService service, ExchangePushJob pushJob) {
        super(uri);
        this.uri = uri;
        this.matchFactory = matchFactory;
        this.marketService = service;
        this.exchangePushJob = pushJob;
    }

    @Override
    public void onOpen(ServerHandshake shake) {
        logger.info("[WebSocketHuobi] Mulai menerima data harga melalui WebSocket...");
        if (null != this.matchFactory.getMatchMap() && this.matchFactory.getMatchMap().size() > 0) {
            for(String symbol : this.matchFactory.getMatchMap().keySet()) {
                if (skip.contains(symbol)) continue;
                if(!subCoinList.contains(symbol)){
                    subCoinList.add(symbol);
                }
                // Berlangganan data kedalaman order book
                String depthTopic = String.format(DEPTH, symbol.replace("/", "").toLowerCase());
                logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan data kedalaman pasar: " + depthTopic);
                sendWsMarket("sub", depthTopic);

                // Berlangganan ringkasan pasar
                String detailTopic = String.format(DETAIL, symbol.replace("/", "").toLowerCase());
                logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan ringkasan pasar: " + detailTopic);
                sendWsMarket("sub", detailTopic);

                // Berlangganan detail transaksi
                String tradeTopic = String.format(TRADE, symbol.replace("/", "").toLowerCase());
                logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan rincian transaksi: " + tradeTopic);
                sendWsMarket("sub", tradeTopic);

                // Berlangganan data candlestick secara real time
//                for(String period : PERIOD) {
//                    String klineTopic = String.format(KLINE, symbol.replace("/", "").toLowerCase(), period);
//                    logger.info("[WebSocketHuobi][" + symbol + "] Langganan candlestick real time: " + klineTopic);
//                    sendWsMarket("sub", klineTopic);
//                }
            }
        }
    }

    /**
     * Berlangganan data pasar untuk aset baru
     * @param symbol
     */
    public void subNewCoin(String symbol) {
        if (skip.contains(symbol)) return;
        if(!subCoinList.contains(symbol)){
            subCoinList.add(symbol);

            String detailTopic = String.format(DETAIL, symbol.replace("/", "").toLowerCase());
            logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan ringkasan pasar: " + detailTopic);
            sendWsMarket("sub", detailTopic);

            String tradeTopic = String.format(TRADE, symbol.replace("/", "").toLowerCase());
            logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan rincian transaksi: " + tradeTopic);
            sendWsMarket("sub", tradeTopic);

            String depthTopic = String.format(DEPTH, symbol.replace("/", "").toLowerCase());
            logger.info("[WebSocketHuobi][" + symbol + "] Berlangganan data kedalaman pasar: " + depthTopic);
            sendWsMarket("sub", depthTopic);
        }
    }

    // Sinkronkan data candlestick
    public void reqKLineList(String symbol, String period, long from, long to) {
        String topic = String.format(KLINE, symbol.replace("/", "").toLowerCase(), period);

        // WebSocket Huobi membatasi setiap permintaan hingga 300 entri, jadi permintaan perlu dipecah di sini
        long timeGap = to - from; // Selisih waktu
        long divideTime = 0;
        if(period.equals("1min")) divideTime = 60 * 300; // 1 menit * 300 entri
        if(period.equals("5min")) divideTime = 5* 60 * 300;
        if(period.equals("15min")) divideTime = 15* 60 * 300;
        if(period.equals("30min")) divideTime = 30 * 60 * 300;
        if(period.equals("60min")) divideTime = 60 * 60 * 300;
        if(period.equals("4hour")) divideTime = 4 * 60 * 60 * 300;
        if(period.equals("1day")) divideTime = 24 * 60 * 60 * 300;
        if(period.equals("1week")) divideTime = 7 * 24 * 60 * 60 * 300;
        if(period.equals("1mon")) divideTime = 30 * 24 * 60 * 60 * 300;

        if(timeGap > divideTime) {
            long times = timeGap % (divideTime) > 0 ?  (timeGap/(divideTime) + 1) : timeGap/(divideTime);
            long temTo = from;
            long temFrom = from;
            for(int i = 0; i < times; i++) {
                if(temTo + (divideTime) > to) {
                    temTo = to;
                }else{
                    temTo = temTo + (divideTime);
                }
                sendWsMarket("req", topic, temFrom, temTo);
                temFrom = temFrom + divideTime;
            }
        }else{
            sendWsMarket("req", topic, from, to);
        }
    }

    @Override
    public void onMessage(String arg0) {
        if (arg0 != null) {
            logger.info("[WebSocketHuobi] receive message: {}", arg0);
        }
    }

    @Override
    public void onError(Exception arg0) {
        logger.error("[WebSocketHuobi] has error ,the message is :: {}", arg0.getMessage());
        arg0.printStackTrace();
        String message = "";
        try {
            message = new String(arg0.getMessage().getBytes(), "UTF-8");
        } catch (Exception e) {
            e.printStackTrace();
            logger.error("[WebSocketHuobi] has error ,the message is :: {}", message);
        }
    }

    @Override
    public void onClose(int arg0, String arg1, boolean arg2) {
        logger.info("[WebSocketHuobi] connection close: {} - {} - {}", arg0, arg1, arg2);
        int tryTimes = 0;
        // Coba 20 kali
        logger.info("[WebSocketHuobi] Percobaan ke-" + tryTimes + " untuk menyambung ulang");
        if(this.getReadyState().equals(ReadyState.NOT_YET_CONNECTED) || this.getReadyState().equals(ReadyState.CLOSED) || this.getReadyState().equals(ReadyState.CLOSING)) {

            Runnable sendable = new Runnable() {
                @Override
                public void run() {
                    logger.info("[WebSocketHuobi] Memulai koneksi ulang");
                    reconnect();
                }
            };
            new Thread(sendable).start();
        }
    }

    @Override
    public void onMessage(ByteBuffer bytes) {
        try {
            String message = new String(ZipUtils.decompress(bytes.array()), "UTF-8");

            JSONObject jsonObject = JSONObject.parseObject(message);
            if (!"".equals(message)) {
                if (message.indexOf("ping") > 0) {
                    String pong = jsonObject.toString();
                    send(pong.replace("ping", "pong"));
                } else {

                    String id = "";
                    if(jsonObject.containsKey("ch")) {
                        id = jsonObject.getString("ch");
                        if (id == null || id.split("\\.").length < 3) {
                            return;
                        }
                    }
                    if(jsonObject.containsKey("rep")) {
                        id = jsonObject.getString("rep");
                        if (id == null || id.split("\\.").length < 3) {
                            return;
                        }
                    }
                    if(id.equals("")) {
                        return;
                    }
                    StringBuilder sb = new StringBuilder(id.split("\\.")[1]);
                    String symbol = sb.insert(sb.indexOf("usdt"), "/").toString().toUpperCase();
                    if (skip.contains(symbol)) return; // routed to another venue (tradfi1)
                    ContractCoinMatch match = matchFactory.getContractCoinMatch(symbol);
                    if (match == null) return;
                    boolean pooled = match.usesSharedUsdt();

                    String type = id.split("\\.")[2];

                    if(type.equals("kline")) {

                        String data = jsonObject.getString("data");
                        String period = id.split("\\.")[3];

                        if (null != data && !"".equals(data) && JSONUtils.isJsonArray(data)) {

                            Poke poke = pooled ? null : marketService.findPoke(symbol,type);
                            BigDecimal price = poke==null ? null : BigDecimal.valueOf(Double.parseDouble(poke.getPrice()));

                            JSONArray klineList = jsonObject.getJSONArray("data");

                            for(int i = 0; i < klineList.size(); i++) {
                                JSONObject klineObj = klineList.getJSONObject(i);

                                BigDecimal open = (price==null || i==0)? klineObj.getBigDecimal("open") : price; // Harga penutupan
                                BigDecimal close = (price==null || i==klineList.size()-1) ? klineObj.getBigDecimal("close") : price; // Harga penutupan
                                BigDecimal high = price==null ? klineObj.getBigDecimal("high") : price; // Harga penutupan
                                BigDecimal low = price==null ? klineObj.getBigDecimal("low") : price; // Harga penutupan
                                BigDecimal amount = klineObj.getBigDecimal("amount"); // Harga penutupan
                                BigDecimal vol = klineObj.getBigDecimal("vol"); // Harga penutupan
                                int count = klineObj.getIntValue("count"); // Harga penutupan
                                long time = klineObj.getLongValue("id");

                                KLine kline = new KLine(period);
                                kline.setClosePrice(close);
                                kline.setCount(count);
                                kline.setHighestPrice(high);
                                kline.setLowestPrice(low);
                                kline.setOpenPrice(open);
                                kline.setTime(time);
                                kline.setTurnover(amount.multiply(BigDecimal.valueOf(VOLUME_PERCENT)));
                                kline.setVolume(vol.multiply(BigDecimal.valueOf(VOLUME_PERCENT)));
                                marketService.saveKLine(symbol, kline);

                                // Kirim data candlestick (jika hanya ada satu entri, itu candlestick terbaru dan perlu dikirim ke grafik candlestick di frontend)
                                if(klineList.size() == 1) {
                                    //logger.info("Pengiriman candlestick: " + kline.getPeriod() + " - " + symbol + " - " + kline.getTime());
                                    exchangePushJob.pushTickKline(symbol, kline);
                                }else if(klineList.size() > 1){
                                    if(i == klineList.size() - 1) {
                                        //logger.info("Pengiriman candlestick: " + kline.getPeriod() + " - " + symbol + " - " + kline.getTime());
                                        exchangePushJob.pushTickKline(symbol, kline);
                                    }
                                }
                            }
                        }
                    }else if(type.equals("depth")){
                        String tick = jsonObject.getString("tick");
                        if (null != tick && !"".equals(tick) && JSONUtils.isJsonObject(tick)) {

                            Poke poke = pooled ? null : marketService.findPoke(symbol,type);
                            BigDecimal price = poke==null ? null : BigDecimal.valueOf(Double.parseDouble(poke.getPrice()));

                            JSONObject plateObj = JSONObject.parseObject(tick);

                            // Kedalaman sisi beli order book
                            JSONArray bids = plateObj.getJSONArray("bids");
                            List<TradePlateItem> buyItems = new ArrayList<>();
                            for(int i = 0; i < bids.size(); i++) {
                                TradePlateItem item = new TradePlateItem();
                                JSONArray itemObj = bids.getJSONArray(i);
                                item.setPrice(price==null ? itemObj.getBigDecimal(0) : price);
                                item.setAmount(itemObj.getBigDecimal(1));
                                buyItems.add(item);
                            }

                            // Kedalaman sisi jual order book
                            JSONArray asks = plateObj.getJSONArray("asks");
                            List<TradePlateItem> sellItems = new ArrayList<>();
                            for(int i = 0; i < asks.size(); i++) {
                                TradePlateItem item = new TradePlateItem();
                                JSONArray itemObj = asks.getJSONArray(i);
                                item.setPrice(price==null ? itemObj.getBigDecimal(0) : price);
                                item.setAmount(itemObj.getBigDecimal(1));
                                sellItems.add(item);
                            }
                            // Perbarui data order book
                            this.matchFactory.getContractCoinMatch(symbol).refreshPlate(buyItems, sellItems);
                            // tradfi1: HTX pushes `detail` (the price) only when a trade prints, `depth` about every second.
                            // A live book means the last trade price is still current: the stale guard must not fire.
                            this.matchFactory.getContractCoinMatch(symbol).feedAlive();

                            //logger.info("[WebSocketHuobi] Pembaruan order book: total {} entri bids, total {} entri asks", bids.size(), asks.size());
                        }
                    }else if(type.equals("detail")){ // Ringkasan data pasar
                        String tick = jsonObject.getString("tick");
                        if (null != tick && !"".equals(tick) && JSONUtils.isJsonObject(tick)) {
                            JSONObject detailObj = JSONObject.parseObject(tick);
                            Poke poke = pooled ? null : marketService.findPoke(symbol,type);
                            BigDecimal price = poke==null ? null : BigDecimal.valueOf(Double.parseDouble(poke.getPrice()));

                            BigDecimal amount = detailObj.getBigDecimal("amount");
                            BigDecimal open = price==null ? detailObj.getBigDecimal("open") : price;
                            BigDecimal close = price==null ? detailObj.getBigDecimal("close") : price;
                            BigDecimal high = price==null ? detailObj.getBigDecimal("high") : price;
                            BigDecimal count = detailObj.getBigDecimal("count");
                            BigDecimal low = price==null ? detailObj.getBigDecimal("low") : price;
                            BigDecimal vol = detailObj.getBigDecimal("vol");

                            CoinThumb thumb = new CoinThumb();
                            thumb.setOpen(open);
                            thumb.setClose(close);
                            thumb.setHigh(high);
                            thumb.setLow(low);
                            thumb.setVolume(amount.multiply(BigDecimal.valueOf(VOLUME_PERCENT))); // Volume eksekusi
                            thumb.setTurnover(vol.multiply(BigDecimal.valueOf(VOLUME_PERCENT))); // Nilai transaksi
                            this.matchFactory.getContractCoinMatch(symbol).refreshThumb(thumb);

                            // Pemicu order atau likuidasi
                            if (pooled) match.refreshPrice(close, jsonObject.getLongValue("ts"));
                            else match.refreshPrice(close);
                            //logger.info("[WebSocketHuobi] Pembaruan harga: {}", close);
                        }
                    }else if(type.equals("trade")) { // Detail transaksi
                        String tick = jsonObject.getString("tick");
                        if (null != tick && !"".equals(tick) && JSONUtils.isJsonObject(tick)) {
                            Poke poke = pooled ? null : marketService.findPoke(symbol,type);
                            BigDecimal pokePrice = poke==null ? null : BigDecimal.valueOf(Double.parseDouble(poke.getPrice()));
                            JSONObject detailObj = JSONObject.parseObject(tick);
                            JSONArray tradeList = detailObj.getJSONArray("data");
                            List<ContractTrade> tradeArrayList = new ArrayList<ContractTrade>();
                            for(int i = 0; i < tradeList.size(); i++) {
                                BigDecimal amount = tradeList.getJSONObject(i).getBigDecimal("amount");
                                BigDecimal price = pokePrice==null ? tradeList.getJSONObject(i).getBigDecimal("price") : pokePrice;
                                String direction = tradeList.getJSONObject(i).getString("direction");
                                long time = tradeList.getJSONObject(i).getLongValue("ts");
                                String tradeId = tradeList.getJSONObject(i).getString("tradeId");

                                // Buat transaksi
                                ContractTrade trade = new ContractTrade();
                                trade.setAmount(amount);
                                trade.setPrice(price);
                                if(direction.equals("buy")) {
                                    trade.setDirection(ContractOrderDirection.BUY);
                                    trade.setBuyOrderId(tradeId);
                                    trade.setBuyTurnover(amount.multiply(price));
                                }else{
                                    trade.setDirection(ContractOrderDirection.SELL);
                                    trade.setSellOrderId(tradeId);
                                    trade.setSellTurnover(amount.multiply(price));
                                }
                                trade.setSymbol(symbol);
                                trade.setTime(time);

                                tradeArrayList.add(trade);

                                // Perbarui riwayat transaksi
                                this.matchFactory.getContractCoinMatch(symbol).refreshLastedTrade(tradeArrayList);
                            }

                            //logger.info("[WebSocketHuobi] Pembaruan detail transaksi: total {} entri", tradeArrayList.size());
                        }
                    }
                }
            }
        } catch (CharacterCodingException e) {
            e.printStackTrace();
            logger.error("[WebSocketHuobi] websocket exception: {}", e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            logger.error("[WebSocketHuobi] websocket exception: {}", e.getMessage());
        }
    }

    public void sendWsMarket(String op, String topic) {
        JSONObject req = new JSONObject();
        req.put(op, topic);
        send(req.toString());
    }

    public void sendWsMarket(String op, String topic, long from, long to) {
        JSONObject req = new JSONObject();
        req.put(op, topic);
        req.put("from", from);
        req.put("to", to);
        send(req.toString());
    }
}

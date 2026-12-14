package com.rasio.exchange.matching.Trader;

import com.rasio.exchange.core.entity.ExchangeCoinPublishType;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.ExchangeOrderType;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.MergeOrder;
import com.rasio.exchange.core.entity.TradePlate;

import com.alibaba.fastjson.JSON;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

public class CoinTrader {
    private String symbol;
    private KafkaTemplate<String,String> kafkaTemplate;
    //Presisi aset dasar
    private int coinScale = 4;
    //Presisi aset kuotasi
    private int baseCoinScale = 4;
    private Logger logger = LoggerFactory.getLogger(CoinTrader.class);
    //Daftar tertaut order beli limit, diurutkan dari harga tertinggi ke terendah
    private TreeMap<BigDecimal,MergeOrder> buyLimitPriceQueue;
    //Daftar tertaut order jual limit, diurutkan dari harga terendah ke tertinggi
    private TreeMap<BigDecimal,MergeOrder> sellLimitPriceQueue;
    //Daftar tertaut order beli harga pasar, diurutkan dari waktu paling awal ke paling akhir
    private LinkedList<ExchangeOrder> buyMarketQueue;
    //Daftar tertaut order jual harga pasar, diurutkan dari waktu paling awal ke paling akhir
    private LinkedList<ExchangeOrder> sellMarketQueue;
    //Informasi order book sisi jual
    private TradePlate sellTradePlate;
    //Informasi order book sisi beli
    private TradePlate buyTradePlate;
    //Apakah perdagangan sedang dijeda
    private boolean tradingHalt = false;
    private volatile boolean ready = false;
    //Informasi pasangan perdagangan
    private ExchangeCoinPublishType publishType;
    private String clearTime;
    
    private SimpleDateFormat dateTimeFormat;
    //E1: optional write-ahead journal; null = legacy behaviour (default)
    private volatile TradeJournal journal;

    public CoinTrader(String symbol){
        this.symbol = symbol;
        initialize();
    }

    /**
     * Inisialisasi thread perdagangan
     */
    public void initialize(){
        logger.info("init CoinTrader for symbol {}",symbol);
        //Urutkan antrean order beli dari harga tertinggi ke terendah
        buyLimitPriceQueue = new TreeMap<>(Comparator.reverseOrder());
        //Urutkan antrean order jual dari harga terendah ke tertinggi
        this.sellLimitPriceQueue = new TreeMap<>(Comparator.naturalOrder());
        this.buyMarketQueue = new LinkedList<>();
        this.sellMarketQueue = new LinkedList<>();
        this.sellTradePlate = new TradePlate(symbol,ExchangeOrderDirection.SELL);
        this.buyTradePlate = new TradePlate(symbol,ExchangeOrderDirection.BUY);
        this.dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    }

    /**
     * Tambahkan order limit ke antrean. Urutkan order beli dari harga tertinggi ke terendah dan order jual dari harga terendah ke tertinggi
     * @param exchangeOrder
     */
    public void addLimitPriceOrder(ExchangeOrder exchangeOrder){
        if(exchangeOrder.getType() != ExchangeOrderType.LIMIT_PRICE){
            return ;
        }
        //logger.info("addLimitPriceOrder,orderId = {}", exchangeOrder.getOrderId());
        TreeMap<BigDecimal,MergeOrder> list;
        if(exchangeOrder.getDirection() == ExchangeOrderDirection.BUY){
            list = buyLimitPriceQueue;
            buyTradePlate.add(exchangeOrder);
            if(ready) {
                sendTradePlateMessage(buyTradePlate);
            }
        } else {
            list = sellLimitPriceQueue;
            sellTradePlate.add(exchangeOrder);
            if(ready) {
                sendTradePlateMessage(sellTradePlate);
            }
        }
        synchronized (list) {
            MergeOrder mergeOrder = list.get(exchangeOrder.getPrice());
            if(mergeOrder == null){
                mergeOrder = new MergeOrder();
                mergeOrder.add(exchangeOrder);
                list.put(exchangeOrder.getPrice(),mergeOrder);
            }
            else {
                mergeOrder.add(exchangeOrder);
            }
        }
    }

    public void addMarketPriceOrder(ExchangeOrder exchangeOrder){
        if(exchangeOrder.getType() != ExchangeOrderType.MARKET_PRICE){
            return ;
        }
        logger.info("addMarketPriceOrder,orderId = {}", exchangeOrder.getOrderId());
        LinkedList<ExchangeOrder> list = exchangeOrder.getDirection() == ExchangeOrderDirection.BUY ? buyMarketQueue : sellMarketQueue;
        synchronized (list) {
            list.addLast(exchangeOrder);
        }
    }

    public void trade(List<ExchangeOrder> orders) throws ParseException{
        if(tradingHalt) {
            return ;
        }
        for(ExchangeOrder order:orders){
            trade(order);
        }
    }


    /**
     * Cocokkan order yang masuk secara aktif; masukkan order ke antrean jika belum terisi penuh
     * @param exchangeOrder
     * @throws ParseException 
     */
    public void trade(ExchangeOrder exchangeOrder) throws ParseException{
        TradeJournal j = this.journal;
        if (j == null) {
            doTrade(exchangeOrder);
            return;
        }
        //E1: serialise + log the command before it touches the book
        synchronized (j.lock()) {
            if (!isTradable(exchangeOrder)) {
                return;
            }
            if (!j.beforeOrder(exchangeOrder)) {
                return;
            }
            try {
                doTrade(exchangeOrder);
            } catch (ParseException | RuntimeException e) {
                // Do not flush or refund from a partly modified book. Restart from the last complete WAL command.
                logger.error("Pencocokan Spot dihentikan sebelum komit WAL", e);
                Runtime.getRuntime().halt(72);
                throw e;
            }
            j.commit();
        }
    }

    /**
     * E1: every order resting in the book, in an order that {@link #restoreOrder} can replay to rebuild
     * identical queues (limit buy levels best-first, limit sell levels best-first, FIFO inside a level,
     * then the two market queues). Caller should hold the journal lock.
     */
    public List<ExchangeOrder> bookInRestoreOrder() {
        List<ExchangeOrder> out = new ArrayList<>();
        collectLimit(buyLimitPriceQueue, out);
        collectLimit(sellLimitPriceQueue, out);
        synchronized (buyMarketQueue) {
            out.addAll(buyMarketQueue);
        }
        synchronized (sellMarketQueue) {
            out.addAll(sellMarketQueue);
        }
        return out;
    }

    private void collectLimit(TreeMap<BigDecimal, MergeOrder> queue, List<ExchangeOrder> out) {
        synchronized (queue) {
            for (MergeOrder level : queue.values()) {
                Iterator<ExchangeOrder> it = level.iterator();
                while (it.hasNext()) {
                    out.add(it.next());
                }
            }
        }
    }

    /** E1: puts an already-partially-filled order straight back on the book (no matching, no journal). */
    public void restoreOrder(ExchangeOrder order) {
        if (order.getType() == ExchangeOrderType.MARKET_PRICE) {
            addMarketPriceOrder(order);
        } else {
            addLimitPriceOrder(order);
        }
    }

    /** Same early-exit rules as {@link #doTrade}; only commands that pass are journaled. */
    private boolean isTradable(ExchangeOrder exchangeOrder) {
        if (tradingHalt) {
            return false;
        }
        if (!symbol.equalsIgnoreCase(exchangeOrder.getSymbol())) {
            return false;
        }
        if (exchangeOrder.getType() == ExchangeOrderType.LIMIT_PRICE
                && exchangeOrder.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return exchangeOrder.getAmount().signum() > 0 && !exchangeOrder.isCompleted();
    }

    private void doTrade(ExchangeOrder exchangeOrder) throws ParseException{
        if(tradingHalt) {
            return ;
        }
        //logger.info("trade order={}",exchangeOrder);
        if(!symbol.equalsIgnoreCase(exchangeOrder.getSymbol())){
            logger.info("unsupported symbol,coin={},base={}", exchangeOrder.getCoinSymbol(), exchangeOrder.getBaseSymbol());
            return ;
        }
        if (exchangeOrder.getAmount().signum() <= 0 || exchangeOrder.isCompleted()) {
            return ;
        }

        TreeMap<BigDecimal,MergeOrder> limitPriceOrderList;
        LinkedList<ExchangeOrder> marketPriceOrderList;
        if(exchangeOrder.getDirection() == ExchangeOrderDirection.BUY){
            limitPriceOrderList = sellLimitPriceQueue;
            marketPriceOrderList = sellMarketQueue;
        }
        else{
            limitPriceOrderList = buyLimitPriceQueue;
            marketPriceOrderList = buyMarketQueue;
        }
        if(exchangeOrder.getType() == ExchangeOrderType.MARKET_PRICE){
            //logger.info(">>>>>Order harga pasar>>>Cocokkan dengan order limit");
            //Cocokkan dengan order limit
            matchMarketPriceWithLPList(limitPriceOrderList, exchangeOrder);
        }else if(exchangeOrder.getType() == ExchangeOrderType.LIMIT_PRICE){
            //Harga order limit harus lebih besar dari 0
            if(exchangeOrder.getPrice().compareTo(BigDecimal.ZERO) <= 0){
                return ;
            }
            // Order penjualan kilat tidak perlu perlakuan khusus dan dapat langsung dieksekusi, tetapi tidak boleh dieksekusi pada harga pasar. Terapkan pembatasan ini di exchange-api
            // Hanya mode alokasi proporsional yang perlu perlakuan khusus (pengguna terlebih dahulu memasang sejumlah order beli, lalu administrator memasang order jual dan kuantitasnya dibagikan secara proporsional)
            if(publishType == ExchangeCoinPublishType.FENTAN
            		&& exchangeOrder.getDirection() == ExchangeOrderDirection.SELL) {
            	logger.info(">>>>> Alokasi pro rata order jual: mulai diproses");
            	// Hanya order jual yang masuk antara waktu berakhirnya program dan waktu penyelesaian yang perlu perlakuan khusus
				if(exchangeOrder.getTime().longValue() < dateTimeFormat.parse(clearTime).getTime()) {
					logger.info(">>>>> Alokasi pro rata order jual: masih dalam periode penyelesaian");
					//Eksekusi order jual dengan alokasi proporsional. Order jual program tidak perlu dimasukkan ke order book sisi jual untuk ditampilkan di antarmuka
					matchLimitPriceWithLPListByFENTAN(limitPriceOrderList, exchangeOrder, false);
					return;
				}
            }
            //logger.info(">>>>>Order limit>>>Cocokkan dengan order limit");
            //Cocokkan dengan order limit terlebih dahulu
            matchLimitPriceWithLPList(limitPriceOrderList, exchangeOrder,false);
            if(exchangeOrder.getAmount().compareTo(exchangeOrder.getTradedAmount()) > 0) {
                //logger.info(">>>>Order limit belum terisi penuh>>>>Cocokkan dengan order harga pasar>>>>");
                //Setelah itu, cocokkan dengan order harga pasar
                matchLimitPriceWithMPList(marketPriceOrderList, exchangeOrder);
            }
        }
    }
    /**
     * Aturan pemrosesan transaksi dalam mode penjualan kilat dengan alokasi proporsional
     * @param lpList
     * @param focusedOrder
     * @param canEnterList
     */
    
    public void matchLimitPriceWithLPListByFENTAN(TreeMap<BigDecimal,MergeOrder> lpList, ExchangeOrder focusedOrder,boolean canEnterList) {
    	List<ExchangeTrade> exchangeTrades = new ArrayList<>();
        List<ExchangeOrder> completedOrders = new ArrayList<>();
        synchronized (lpList) {
            Iterator<Map.Entry<BigDecimal,MergeOrder>> mergeOrderIterator = lpList.entrySet().iterator();
            boolean exitLoop = false;
            while (!exitLoop && mergeOrderIterator.hasNext()) {
                Map.Entry<BigDecimal,MergeOrder> entry = mergeOrderIterator.next();
                MergeOrder mergeOrder = entry.getValue();
                Iterator<ExchangeOrder> orderIterator = mergeOrder.iterator();
                //Harga pencocokan order beli tidak boleh melebihi harga order; jika melebihi, keluar
                if (focusedOrder.getDirection() == ExchangeOrderDirection.BUY && mergeOrder.getPrice().compareTo(focusedOrder.getPrice()) > 0) {
                    break;
                }
                //Harga pencocokan order jual tidak boleh lebih rendah dari harga order; jika lebih rendah, keluar
                if (focusedOrder.getDirection() == ExchangeOrderDirection.SELL && mergeOrder.getPrice().compareTo(focusedOrder.getPrice()) < 0) {
                    break;
                }
                BigDecimal totalAmount = mergeOrder.getTotalAmount();
                while (orderIterator.hasNext()) {
                    ExchangeOrder matchOrder = orderIterator.next();
                    //Proses pencocokan
                    ExchangeTrade trade = processMatchByFENTAN(focusedOrder, matchOrder, totalAmount);
                    exchangeTrades.add(trade);
                    //Periksa apakah order lawan sudah terisi penuh
                    if (matchOrder.isCompleted()) {
                        //Hapus order lawan yang sedang dicocokkan jika sudah terisi penuh
                        orderIterator.remove();
                        completedOrders.add(matchOrder);
                    }
                    //Periksa apakah order yang diproses sudah terisi penuh
                    if (focusedOrder.isCompleted()) {
                        //Transaksi selesai
                        completedOrders.add(focusedOrder);
                        //Keluar dari perulangan
                        exitLoop = true;
                        break;
                    }
                }
                if(mergeOrder.size() == 0){
                    mergeOrderIterator.remove();
                }
            }
        }
        //Jika order belum terisi penuh, masukkan ke daftar
        if (focusedOrder.getTradedAmount().compareTo(focusedOrder.getAmount()) < 0 && canEnterList) {
            addLimitPriceOrder(focusedOrder);
        }
        //Kirim hasil pencocokan setiap order secara batch
        handleExchangeTrade(exchangeTrades);
        if(completedOrders.size() > 0){
            orderCompleted(completedOrders);
            TradePlate plate = focusedOrder.getDirection() == ExchangeOrderDirection.BUY ? sellTradePlate : buyTradePlate;
            sendTradePlateMessage(plate);
        }
    }
    /**
     * Cocokkan order limit dengan antrean order limit
     * @param lpList Antrean order lawan berjenis limit
     * @param focusedOrder Order yang diperdagangkan
     */
    public void matchLimitPriceWithLPList(TreeMap<BigDecimal,MergeOrder> lpList, ExchangeOrder focusedOrder,boolean canEnterList){
        List<ExchangeTrade> exchangeTrades = new ArrayList<>();
        List<ExchangeOrder> completedOrders = new ArrayList<>();
        synchronized (lpList) {
            Iterator<Map.Entry<BigDecimal,MergeOrder>> mergeOrderIterator = lpList.entrySet().iterator();
            boolean exitLoop = false;
            while (!exitLoop && mergeOrderIterator.hasNext()) {
                Map.Entry<BigDecimal,MergeOrder> entry = mergeOrderIterator.next();
                MergeOrder mergeOrder = entry.getValue();
                Iterator<ExchangeOrder> orderIterator = mergeOrder.iterator();

                //Harga pencocokan order beli tidak boleh melebihi harga order; jika melebihi, keluar
                if (focusedOrder.getDirection() == ExchangeOrderDirection.BUY && mergeOrder.getPrice().compareTo(focusedOrder.getPrice()) > 0) {
                    break;
                }
                //Harga pencocokan order jual tidak boleh lebih rendah dari harga order; jika lebih rendah, keluar
                if (focusedOrder.getDirection() == ExchangeOrderDirection.SELL && mergeOrder.getPrice().compareTo(focusedOrder.getPrice()) < 0) {
                    break;
                }
                while (orderIterator.hasNext()) {
                    ExchangeOrder matchOrder = orderIterator.next();

                    //Proses pencocokan
                    ExchangeTrade trade = processMatch(focusedOrder, matchOrder);
                    exchangeTrades.add(trade);
                    //Periksa apakah order lawan sudah terisi penuh
                    if (matchOrder.isCompleted()) {
                        //Hapus order lawan yang sedang dicocokkan jika sudah terisi penuh
                        orderIterator.remove();
                        completedOrders.add(matchOrder);
                    }
                    //Periksa apakah order yang diproses sudah terisi penuh
                    if (focusedOrder.isCompleted()) {
                        //Transaksi selesai
                        completedOrders.add(focusedOrder);
                        //Keluar dari perulangan
                        exitLoop = true;
                        break;
                    }
                }
                if(mergeOrder.size() == 0){
                    mergeOrderIterator.remove();
                }
            }
        }
        //Jika order belum terisi penuh, masukkan ke daftar
        if (focusedOrder.getTradedAmount().compareTo(focusedOrder.getAmount()) < 0 && canEnterList) {
            addLimitPriceOrder(focusedOrder);
        }
        //Kirim hasil pencocokan setiap order secara batch
        handleExchangeTrade(exchangeTrades);
        if(completedOrders.size() > 0){
            orderCompleted(completedOrders);
            TradePlate plate = focusedOrder.getDirection() == ExchangeOrderDirection.BUY ? sellTradePlate : buyTradePlate;
            sendTradePlateMessage(plate);
        }
    }

    /**
     * Cocokkan order limit dengan antrean order harga pasar
     * @param mpList Antrean order lawan berjenis harga pasar
     * @param focusedOrder Order yang diperdagangkan
     */
    public void matchLimitPriceWithMPList(LinkedList<ExchangeOrder> mpList,ExchangeOrder focusedOrder){
        List<ExchangeTrade> exchangeTrades = new ArrayList<>();
        List<ExchangeOrder> completedOrders = new ArrayList<>();
        synchronized (mpList) {
            Iterator<ExchangeOrder> iterator = mpList.iterator();
            while (iterator.hasNext()) {
                ExchangeOrder matchOrder = iterator.next();
                ExchangeTrade trade = processMatch(focusedOrder, matchOrder);
                logger.info(">>>>>"+trade);
                if(trade != null){
                    exchangeTrades.add(trade);
                }
                //Periksa apakah order lawan sudah terisi penuh. Untuk order harga pasar, amount adalah volume eksekusi
                if(matchOrder.isCompleted()){
                    iterator.remove();
                    completedOrders.add(matchOrder);
                }
                //Periksa apakah order taker sudah terisi penuh dengan memeriksa apakah seluruh volumenya sudah dieksekusi
                if (focusedOrder.isCompleted()) {
                    //Transaksi selesai
                    completedOrders.add(focusedOrder);
                    //Keluar dari perulangan
                    break;
                }
            }
        }
        //Jika order belum terisi penuh, masukkan ke daftar
        if (focusedOrder.getTradedAmount().compareTo(focusedOrder.getAmount()) < 0) {
            addLimitPriceOrder(focusedOrder);
        }
        //Kirim hasil pencocokan setiap order secara batch
        handleExchangeTrade(exchangeTrades);
        orderCompleted(completedOrders);
    }


    /**
     * Cocokkan order harga pasar dengan daftar order limit di sisi lawan
     * @param lpList  Daftar order lawan berjenis limit
     * @param focusedOrder Order yang menunggu eksekusi
     */
    public void matchMarketPriceWithLPList(TreeMap<BigDecimal,MergeOrder> lpList, ExchangeOrder focusedOrder){
        List<ExchangeTrade> exchangeTrades = new ArrayList<>();
        List<ExchangeOrder> completedOrders = new ArrayList<>();
        synchronized (lpList) {
            Iterator<Map.Entry<BigDecimal,MergeOrder>> mergeOrderIterator = lpList.entrySet().iterator();
            boolean exitLoop = false;
            while (!exitLoop && mergeOrderIterator.hasNext()) {
                Map.Entry<BigDecimal,MergeOrder> entry = mergeOrderIterator.next();
                MergeOrder mergeOrder = entry.getValue();
                Iterator<ExchangeOrder> orderIterator = mergeOrder.iterator();
                while (orderIterator.hasNext()) {
                    ExchangeOrder matchOrder = orderIterator.next();
                    //Proses pencocokan
                    ExchangeTrade trade = processMatch(focusedOrder, matchOrder);
                    if (trade != null) {
                        exchangeTrades.add(trade);
                    }
                    //Periksa apakah order lawan sudah terisi penuh
                    if (matchOrder.isCompleted()) {
                        //Hapus order lawan yang sedang dicocokkan jika sudah terisi penuh
                        orderIterator.remove();
                        completedOrders.add(matchOrder);
                    }
                    //Periksa apakah order utama sudah terisi penuh
                    if (focusedOrder.isCompleted()) {
                        completedOrders.add(focusedOrder);
                        //Keluar dari perulangan
                        exitLoop = true;
                        break;
                    }
                }
                if(mergeOrder.size() == 0){
                    mergeOrderIterator.remove();
                }
            }
        }
        //Jika order belum terisi penuh, masukkan ke daftar. Hitung order beli harga pasar berdasarkan volume eksekusi
        if (focusedOrder.getDirection() == ExchangeOrderDirection.SELL&&focusedOrder.getTradedAmount().compareTo(focusedOrder.getAmount()) < 0
                || focusedOrder.getDirection() == ExchangeOrderDirection.BUY&& focusedOrder.getTurnover().compareTo(focusedOrder.getAmount()) < 0) {
            addMarketPriceOrder(focusedOrder);
        }
        //Kirim hasil pencocokan setiap order secara batch
        handleExchangeTrade(exchangeTrades);
        if(completedOrders.size() > 0){
            orderCompleted(completedOrders);
            TradePlate plate = focusedOrder.getDirection() == ExchangeOrderDirection.BUY ? sellTradePlate : buyTradePlate;
            sendTradePlateMessage(plate);
        }
    }

    /**
     * Hitung sisa kuantitas order yang masih bisa dieksekusi
     * @param order Order
     * @param dealPrice Harga eksekusi
     * @return
     */
    private BigDecimal calculateTradedAmount(ExchangeOrder order, BigDecimal dealPrice){
        if(order.getDirection() == ExchangeOrderDirection.BUY && order.getType() == ExchangeOrderType.MARKET_PRICE){
            //Sisa volume yang dapat dieksekusi
            BigDecimal leftTurnover = order.getAmount().subtract(order.getTurnover());
            return leftTurnover.divide(dealPrice,coinScale,BigDecimal.ROUND_DOWN);
        }
        else{
            return  order.getAmount().subtract(order.getTradedAmount());
        }
    }

    /**
     * Sesuaikan sisa nilai transaksi order harga pasar. Tandai order selesai jika nilai sisanya tidak mencukupi
     * @param order
     * @param dealPrice
     * @return
     */
    private BigDecimal adjustMarketOrderTurnover(ExchangeOrder order, BigDecimal dealPrice){
        if(order.getDirection() == ExchangeOrderDirection.BUY && order.getType() == ExchangeOrderType.MARKET_PRICE){
            BigDecimal leftTurnover = order.getAmount().subtract(order.getTurnover());
            if(leftTurnover.divide(dealPrice,coinScale,BigDecimal.ROUND_DOWN)
                    .compareTo(BigDecimal.ZERO)==0){
                order.setTurnover(order.getAmount());
                return leftTurnover;
            }
        }
        return BigDecimal.ZERO;
    }

    /**
     * Proses dua order yang saling cocok
     * @param focusedOrder Order utama
     * @param matchOrder Order lawan yang cocok
     * @return
     */
    private ExchangeTrade processMatch(ExchangeOrder focusedOrder, ExchangeOrder matchOrder){
        //Kuantitas yang perlu ditransaksikan, volume eksekusi, harga eksekusi, kuantitas tersedia
        BigDecimal needAmount,dealPrice,availAmount;
        //Jika order lawan adalah order limit, gunakan harganya sebagai harga eksekusi
        if(matchOrder.getType() == ExchangeOrderType.LIMIT_PRICE){
            dealPrice = matchOrder.getPrice();
        }
        else {
            dealPrice = focusedOrder.getPrice();
        }
        //Harga eksekusi harus lebih besar dari 0
        if(dealPrice.compareTo(BigDecimal.ZERO) <= 0){
            return null;
        }
        needAmount = calculateTradedAmount(focusedOrder,dealPrice);
        availAmount = calculateTradedAmount(matchOrder,dealPrice);
        //Hitung volume eksekusi
        BigDecimal tradedAmount = (availAmount.compareTo(needAmount) >= 0 ? needAmount : availAmount);
        logger.info("dealPrice={},amount={}",dealPrice,tradedAmount);
        //Jika nilai transaksi 0, sisa dana tidak dapat digunakan untuk transaksi; keluar
        if(tradedAmount.compareTo(BigDecimal.ZERO) == 0){
            return null;
        }

        //Hitung nilai transaksi dengan presisi yang memadai
        BigDecimal turnover = tradedAmount.multiply(dealPrice);
        matchOrder.setTradedAmount(matchOrder.getTradedAmount().add(tradedAmount));
        matchOrder.setTurnover(matchOrder.getTurnover().add(turnover));
        focusedOrder.setTradedAmount(focusedOrder.getTradedAmount().add(tradedAmount));
        focusedOrder.setTurnover(focusedOrder.getTurnover().add(turnover));

        //Buat catatan eksekusi transaksi
        ExchangeTrade exchangeTrade = new ExchangeTrade();
        exchangeTrade.setSymbol(symbol);
        exchangeTrade.setAmount(tradedAmount);
        exchangeTrade.setDirection(focusedOrder.getDirection());
        exchangeTrade.setPrice(dealPrice);
        exchangeTrade.setBuyTurnover(turnover);
        exchangeTrade.setSellTurnover(turnover);
        //Koreksi sisa nilai transaksi order harga pasar
        if(ExchangeOrderType.MARKET_PRICE == focusedOrder.getType() && focusedOrder.getDirection() == ExchangeOrderDirection.BUY){
            BigDecimal adjustTurnover = adjustMarketOrderTurnover(focusedOrder,dealPrice);
            exchangeTrade.setBuyTurnover(turnover.add(adjustTurnover));
        }
        else if(ExchangeOrderType.MARKET_PRICE == matchOrder.getType() && matchOrder.getDirection() == ExchangeOrderDirection.BUY){
            BigDecimal adjustTurnover = adjustMarketOrderTurnover(matchOrder,dealPrice);
            exchangeTrade.setBuyTurnover(turnover.add(adjustTurnover));
        }

        if (focusedOrder.getDirection() == ExchangeOrderDirection.BUY) {
            exchangeTrade.setBuyOrderId(focusedOrder.getOrderId());
            exchangeTrade.setSellOrderId(matchOrder.getOrderId());
        } else {
            exchangeTrade.setBuyOrderId(matchOrder.getOrderId());
            exchangeTrade.setSellOrderId(focusedOrder.getOrderId());
        }

        exchangeTrade.setTime(Calendar.getInstance().getTimeInMillis());
        if(matchOrder.getType() == ExchangeOrderType.LIMIT_PRICE){
            if(matchOrder.getDirection() == ExchangeOrderDirection.BUY){
                buyTradePlate.remove(matchOrder,tradedAmount);
            }
            else{
                sellTradePlate.remove(matchOrder,tradedAmount);
            }
        }
        return  exchangeTrade;
    }

    /**
     * Proses dua order yang saling cocok
     * @param focusedOrder Order utama
     * @param matchOrder Order lawan yang cocok
     * @return
     */
    private ExchangeTrade processMatchByFENTAN(ExchangeOrder focusedOrder, ExchangeOrder matchOrder, BigDecimal totalAmount){
        //Kuantitas yang perlu ditransaksikan, volume eksekusi, harga eksekusi, kuantitas tersedia
        BigDecimal dealPrice;
        //Jika order lawan adalah order limit, gunakan harganya sebagai harga eksekusi
        if(matchOrder.getType() == ExchangeOrderType.LIMIT_PRICE){
            dealPrice = matchOrder.getPrice();
        }
        else {
            dealPrice = focusedOrder.getPrice();
        }
        //Harga eksekusi harus lebih besar dari 0
        if(dealPrice.compareTo(BigDecimal.ZERO) <= 0){
            return null;
        }
        // Jumlah yang dieksekusi = total kuantitas order jual penerbitan * proporsi kuantitas order lawan (contoh: 1.2345%)
        //Hitung volume eksekusi
        BigDecimal tradedAmount = focusedOrder.getAmount().multiply(matchOrder.getAmount().divide(totalAmount, 8, BigDecimal.ROUND_HALF_DOWN)).setScale(8, BigDecimal.ROUND_HALF_DOWN);
        logger.info("dealPrice={},amount={}",dealPrice,tradedAmount);
        //Jika nilai transaksi 0, sisa dana tidak dapat digunakan untuk transaksi; keluar
        if(tradedAmount.compareTo(BigDecimal.ZERO) == 0){
            return null;
        }

        //Hitung nilai transaksi dengan presisi yang memadai
        BigDecimal turnover = tradedAmount.multiply(dealPrice).setScale(8, BigDecimal.ROUND_HALF_DOWN);
        matchOrder.setTradedAmount(matchOrder.getTradedAmount().add(tradedAmount).setScale(8, BigDecimal.ROUND_HALF_DOWN));
        matchOrder.setTurnover(matchOrder.getTurnover().add(turnover).setScale(8, BigDecimal.ROUND_HALF_DOWN));
        focusedOrder.setTradedAmount(focusedOrder.getTradedAmount().add(tradedAmount).setScale(8, BigDecimal.ROUND_HALF_DOWN));
        focusedOrder.setTurnover(focusedOrder.getTurnover().add(turnover).setScale(8, BigDecimal.ROUND_HALF_DOWN));

        //Buat catatan eksekusi transaksi
        ExchangeTrade exchangeTrade = new ExchangeTrade();
        exchangeTrade.setSymbol(symbol);
        exchangeTrade.setAmount(tradedAmount);
        exchangeTrade.setDirection(focusedOrder.getDirection());
        exchangeTrade.setPrice(dealPrice);
        exchangeTrade.setBuyTurnover(turnover);
        exchangeTrade.setSellTurnover(turnover);

        if (focusedOrder.getDirection() == ExchangeOrderDirection.BUY) {
            exchangeTrade.setBuyOrderId(focusedOrder.getOrderId());
            exchangeTrade.setSellOrderId(matchOrder.getOrderId());
        } else {
            exchangeTrade.setBuyOrderId(matchOrder.getOrderId());
            exchangeTrade.setSellOrderId(focusedOrder.getOrderId());
        }

        exchangeTrade.setTime(Calendar.getInstance().getTimeInMillis());
        if(matchOrder.getType() == ExchangeOrderType.LIMIT_PRICE){
            if(matchOrder.getDirection() == ExchangeOrderDirection.BUY){
                buyTradePlate.remove(matchOrder,tradedAmount);
            }
            else{
                sellTradePlate.remove(matchOrder,tradedAmount);
            }
        }
        return  exchangeTrade;
    }
    
    public void handleExchangeTrade(List<ExchangeTrade> trades){
        //logger.info("handleExchangeTrade:{}", trades);
        if(trades.size() > 0) {
            TradeJournal j = this.journal;
            if (j != null) {
                //E1: assign tradeId + write fills to the WAL before they are published
                //(processMatch may yield null for an unfillable pair; the legacy path publishes "null" entries, which
                // settlement cannot use - the journaled path drops them)
                trades.removeAll(Collections.singleton(null));
                if (trades.isEmpty()) {
                    return;
                }
                j.onFills(trades);
            }
            int maxSize = 1000;
            //Kirim pesan dengan simbol pasangan perdagangan sebagai key
            if(trades.size() > maxSize) {
                int size = trades.size();
                for(int index = 0;index < size;index += maxSize){
                    int length = (size - index) > maxSize ? maxSize : size - index;
                    List<ExchangeTrade> subTrades = trades.subList(index,index + length);
                    kafkaTemplate.send("exchange-trade",JSON.toJSONString(subTrades));
                }
            }
            else {
                kafkaTemplate.send("exchange-trade",JSON.toJSONString(trades));
            }
        }
    }

    /**
     * Kirim notifikasi saat order selesai. Jika ada lebih dari 1000 order, pecah pengiriman menjadi beberapa batch
     * @param orders
     */
    public  void orderCompleted(List<ExchangeOrder> orders){
        //logger.info("orderCompleted ,order={}",orders);
        if(orders.size() > 0) {
            TradeJournal j = this.journal;
            if (j != null) {
                j.onCompleted(orders);
            }
            int maxSize = 1000;
            if(orders.size() > maxSize){
                int size = orders.size();
                for(int index = 0;index < size;index += maxSize){
                    int length = (size - index) > maxSize ? maxSize : size - index;
                    List<ExchangeOrder> subOrders = orders.subList(index,index + length);
                    kafkaTemplate.send("exchange-order-completed", JSON.toJSONString(subOrders));
                }
            }
            else {
                kafkaTemplate.send("exchange-order-completed", JSON.toJSONString(orders));
            }
        }
    }

    /**
     * Kirim pesan saat order book berubah
     * @param plate
     */
    public void sendTradePlateMessage(TradePlate plate){
        //Cegah akses di luar batas array akibat operasi serentak yang dapat membuat harga beli dan jual di order book terbalik
        synchronized (plate) {
            kafkaTemplate.send("exchange-trade-plate", JSON.toJSONString(plate));
        }
    }

    /**
     * Cancel command. Emits the resulting event itself (same topic/payload the consumer used to send).
     * Without a journal this is the legacy contract: an event only when the order was found in the book.
     * With a journal the command is logged first and a miss is resolved against the fate registry
     * (tombstone / idempotent re-emit) instead of silently leaving the frozen funds behind; the event goes
     * through the journal gate so it is only released after the cancel is durable.
     */
    public CancelOutcome cancel(ExchangeOrder exchangeOrder){
        TradeJournal j = this.journal;
        if (j == null) {
            ExchangeOrder removed = cancelOrder(exchangeOrder);
            if (removed == null) {
                return CancelOutcome.none();
            }
            kafkaTemplate.send("exchange-order-cancel-success", JSON.toJSONString(removed));
            return CancelOutcome.canceled(removed);
        }
        synchronized (j.lock()) {
            j.beforeCancel(exchangeOrder);
            try {
                ExchangeOrder removed = cancelOrder(exchangeOrder);
                CancelOutcome outcome;
                if (removed != null) {
                    j.onCancelled(removed);
                    outcome = CancelOutcome.canceled(removed);
                } else {
                    outcome = j.resolveCancelMiss(exchangeOrder);
                }
                if (outcome.isCancelEvent()) {
                    kafkaTemplate.send("exchange-order-cancel-success", JSON.toJSONString(outcome.getOrder()));
                } else if (outcome.getKind() == CancelOutcome.Kind.REEMIT_COMPLETED) {
                    kafkaTemplate.send("exchange-order-completed", JSON.toJSONString(Collections.singletonList(outcome.getOrder())));
                }
                j.commit();
                return outcome;
            } catch (RuntimeException e) {
                logger.error("Pembatalan Spot dihentikan sebelum komit WAL", e);
                Runtime.getRuntime().halt(72);
                throw e;
            }
        }
    }

    /**
     * Batalkan order (operasi primitif langsung, tidak pernah dicatat dalam jurnal - gunakan {@link #cancel(ExchangeOrder)} untuk perintah)
     * @param exchangeOrder
     * @return
     */
    public ExchangeOrder cancelOrder(ExchangeOrder exchangeOrder){
        logger.info("cancelOrder,orderId={}", exchangeOrder.getOrderId());
        if(exchangeOrder.getType() == ExchangeOrderType.MARKET_PRICE){
            //Proses order harga pasar
            Iterator<ExchangeOrder> orderIterator;
            List<ExchangeOrder> list = null;
            if(exchangeOrder.getDirection() == ExchangeOrderDirection.BUY){
                list = this.buyMarketQueue;
            } else{
                list = this.sellMarketQueue;
            }
            synchronized (list) {
                orderIterator = list.iterator();
                while ((orderIterator.hasNext())) {
                    ExchangeOrder order = orderIterator.next();
                    if (order.getOrderId().equalsIgnoreCase(exchangeOrder.getOrderId())) {
                        orderIterator.remove();
                        onRemoveOrder(order);
                        return order;
                    }
                }
            }
        } else {
            //Proses order limit
            TreeMap<BigDecimal,MergeOrder> list = null;
            Iterator<MergeOrder> mergeOrderIterator;
            if(exchangeOrder.getDirection() == ExchangeOrderDirection.BUY){
                list = this.buyLimitPriceQueue;
            } else{
                list = this.sellLimitPriceQueue;
            }
            synchronized (list) {
                MergeOrder mergeOrder = list.get(exchangeOrder.getPrice());
                if(mergeOrder!=null) {
                    Iterator<ExchangeOrder> orderIterator = mergeOrder.iterator();
                    while (orderIterator.hasNext()) {
                        ExchangeOrder order = orderIterator.next();
                        if (order.getOrderId().equalsIgnoreCase(exchangeOrder.getOrderId())) {
                            orderIterator.remove();
                            if (mergeOrder.size() == 0) {
                                list.remove(exchangeOrder.getPrice());
                            }
                            onRemoveOrder(order);
                            return order;
                        }
                    }
                }
            }
        }
        return  null;
    }

    public void onRemoveOrder(ExchangeOrder order){
        if (order.getType() == ExchangeOrderType.LIMIT_PRICE) {
            if (order.getDirection() == ExchangeOrderDirection.BUY) {
                buyTradePlate.remove(order);
                sendTradePlateMessage(buyTradePlate);
            } else {
                sellTradePlate.remove(order);
                sendTradePlateMessage(sellTradePlate);
            }
        }
    }



    public TradePlate getTradePlate(ExchangeOrderDirection direction){
        if(direction == ExchangeOrderDirection.BUY){
            return buyTradePlate;
        }
        else{
            return sellTradePlate;
        }
    }



    /**
     * Cari order di mesin perdagangan
     * @param orderId
     * @param type
     * @param direction
     * @return
     */
    public ExchangeOrder findOrder(String orderId,ExchangeOrderType type,ExchangeOrderDirection direction){
        if(type == ExchangeOrderType.MARKET_PRICE){
            LinkedList<ExchangeOrder> list;
            if(direction == ExchangeOrderDirection.BUY){
                list = this.buyMarketQueue;
            } else{
                list = this.sellMarketQueue;
            }
            synchronized (list) {
                Iterator<ExchangeOrder> orderIterator = list.iterator();
                while ((orderIterator.hasNext())) {
                    ExchangeOrder order = orderIterator.next();
                    if (order.getOrderId().equalsIgnoreCase(orderId)) {
                        return order;
                    }
                }
            }
        } else {
            TreeMap<BigDecimal,MergeOrder> list;
            if(direction == ExchangeOrderDirection.BUY){
                list = this.buyLimitPriceQueue;
            } else{
                list = this.sellLimitPriceQueue;
            }
            synchronized (list) {
                Iterator<Map.Entry<BigDecimal,MergeOrder>> mergeOrderIterator = list.entrySet().iterator();
                while (mergeOrderIterator.hasNext()) {
                    Map.Entry<BigDecimal,MergeOrder> entry = mergeOrderIterator.next();
                    MergeOrder mergeOrder = entry.getValue();
                    Iterator<ExchangeOrder> orderIterator = mergeOrder.iterator();
                    while ((orderIterator.hasNext())) {
                        ExchangeOrder order = orderIterator.next();
                        if (order.getOrderId().equalsIgnoreCase(orderId)) {
                            return order;
                        }
                    }
                }
            }
        }
        return null;
    }

    public TreeMap<BigDecimal,MergeOrder> getBuyLimitPriceQueue() {
        return buyLimitPriceQueue;
    }

    public LinkedList<ExchangeOrder> getBuyMarketQueue() {
        return buyMarketQueue;
    }

    public TreeMap<BigDecimal,MergeOrder> getSellLimitPriceQueue() {
        return sellLimitPriceQueue;
    }

    public LinkedList<ExchangeOrder> getSellMarketQueue() {
        return sellMarketQueue;
    }

    public void setKafkaTemplate(KafkaTemplate<String,String> template){
        this.kafkaTemplate = template;
    }

    /**
     * Sends a message that belongs to this trader through its template. With a journal attached the
     * template is the journal's gate, so the message is only released after the WAL is durable.
     */
    public void publish(String topic, String data){
        kafkaTemplate.send(topic, data);
    }

    public void setJournal(TradeJournal journal){
        this.journal = journal;
    }

    public TradeJournal getJournal(){
        return this.journal;
    }

    /** E1 group commit point (end of a Kafka batch); no-op without a journal. */
    public void flushJournal(){
        TradeJournal j = this.journal;
        if (j != null) {
            j.flush();
        }
    }

    public String getSymbol(){
        return symbol;
    }
    public void setCoinScale(int scale){
        this.coinScale = scale;
    }

    public void setBaseCoinScale(int scale){
        this.baseCoinScale = scale;
    }

    public boolean isTradingHalt(){
        return this.tradingHalt;
    }

    /**
     * Jeda perdagangan; jangan terima order baru
     */
    public void haltTrading(){
        this.tradingHalt = true;
    }

    /**
     * Lanjutkan perdagangan
     */
    public void resumeTrading(){
        this.tradingHalt = false;
    }

    public void stopTrading(){
        //TODO: Hentikan perdagangan dan batalkan semua order saat ini
    }

    public boolean getReady(){
        return this.ready;
    }

    public void setReady(boolean ready){
        this.ready = ready;
    }

    /** E1: blocks until the trader is ready (boot recovery finished) or the timeout elapses. */
    public boolean awaitReady(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!ready && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return ready;
    }
    public void setPublishType(ExchangeCoinPublishType publishType) {
    	this.publishType = publishType;
    }
    public void setClearTime(String clearTime) {
    	this.clearTime = clearTime;
    }
    public int getLimitPriceOrderCount(ExchangeOrderDirection direction){
        int count = 0;
        TreeMap<BigDecimal,MergeOrder> queue = direction == ExchangeOrderDirection.BUY ? buyLimitPriceQueue : sellLimitPriceQueue;
        Iterator<Map.Entry<BigDecimal,MergeOrder>> mergeOrderIterator = queue.entrySet().iterator();
        while (mergeOrderIterator.hasNext()) {
            Map.Entry<BigDecimal,MergeOrder> entry = mergeOrderIterator.next();
            MergeOrder mergeOrder = entry.getValue();
            count += mergeOrder.size();
        }
        return count;
    }
}

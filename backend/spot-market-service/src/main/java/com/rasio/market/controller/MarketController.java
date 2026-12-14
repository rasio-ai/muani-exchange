package com.rasio.market.controller;

import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.exchange.core.entity.ExchangeCoin;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.KLine;
import com.rasio.exchange.core.entity.TradePlateItem;
import com.rasio.exchange.core.service.ExchangeCoinService;
import com.rasio.exchange.core.service.ExchangeTradeService;
import com.rasio.market.service.HtxSpotService;
import com.rasio.market.service.MarketService;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.service.CoinService;


import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rasio.market.component.CoinExchangeRate;
import com.rasio.shared.constant.SysConstant;

import com.rasio.market.processor.CoinProcessor;
import com.rasio.market.processor.CoinProcessorFactory;

import com.rasio.shared.util.MessageResult;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.*;

@Slf4j
@RestController
public class MarketController {
    @Autowired
    private MarketService marketService;
    @Autowired
    private HtxSpotService htxSpotService;
    @Autowired
    private ExchangeCoinService coinService;
    @Autowired
    private CoinService coinInfoService;
    @Autowired
    private CoinProcessorFactory coinProcessorFactory;
    @Autowired
    private ExchangeTradeService exchangeTradeService;
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private RedisTemplate redisTemplate;
    
    @Autowired
    private CoinExchangeRate coinExchangeRate;

    /**
     * Ambil aset perdagangan yang didukung
     * @return
     */
    @RequestMapping("symbol")
    public List<ExchangeCoin> findAllSymbol(){
        List<ExchangeCoin> coins = coinService.findAllVisible();
        return coins;
    }

    @RequestMapping("overview")
    public Map<String,List<CoinThumb>> overview(){
        log.info("/market/overview");
        Map<String,List<CoinThumb>> result = new HashMap<>();
        List<ExchangeCoin> recommendCoin = coinService.findAllByFlag(1);
        List<CoinThumb> recommendThumbs = new ArrayList<>();
        for(ExchangeCoin coin:recommendCoin){
            CoinProcessor processor = coinProcessorFactory.getProcessor(coin.getSymbol());
            if(processor!= null) {
                CoinThumb thumb = processor.getThumb();
                recommendThumbs.add(thumb);
            }
        }
        result.put("recommend",recommendThumbs);
        List<CoinThumb> allThumbs = findSymbolThumb();
        Collections.sort(allThumbs, (o1, o2) -> o2.getChg().compareTo(o1.getChg()));
        int limit = allThumbs.size() > 5 ? 5 : allThumbs.size();
        result.put("changeRank",allThumbs.subList(0,limit));
        return result;
    }
    
    @RequestMapping("engines")
	public Map<String, Integer> engines() {
		Map<String, CoinProcessor> processorList = coinProcessorFactory.getProcessorMap();
		Map<String, Integer> symbols = new HashMap<String, Integer>();
		processorList.forEach((key, processor) -> {
			if(processor.isStopKline()) {
				symbols.put(key, 2);
			}else {
				symbols.put(key, 1);
			}
		});
		return symbols;
	}

    /**
     * Ambil detail aset
     * @param symbol
     * @return
     */
    @RequestMapping("coin-info")
    public Coin findCoin(String unit){
        Coin coin = coinInfoService.findByUnit(unit);
        coin.setColdWalletAddress("");//Sembunyikan alamat cold wallet
        return coin;
    }
    
    /** Kuotasi tampilan dalam IDR per USDT, bukan konfirmasi pembayaran. */
    @RequestMapping("ctc-usdt")
    public MessageResult ctcUsdt() {
        CoinExchangeRate.IdrQuote quote = coinExchangeRate.idrQuote();
        if (quote == null) return MessageResult.error(503, "Kurs USDT/IDR belum tersedia.");
        JSONObject obj = new JSONObject();
        obj.put("buy", quote.rate);
        obj.put("sell", quote.rate.subtract(quote.rate.multiply(new BigDecimal("0.011")).setScale(2, BigDecimal.ROUND_DOWN))
                .setScale(2, BigDecimal.ROUND_DOWN));
        obj.put("currency", "IDR");
        obj.put("source", quote.source);
        obj.put("updatedAt", quote.updatedAt);
        return MessageResult.getSuccessInstance("Berhasil", obj);
    }
    
    /**
     * Ambil detail pasangan perdagangan tertentu
     * @param symbol
     * @return
     */
    @RequestMapping("symbol-info")
    public ExchangeCoin findSymbol(String symbol){
        ExchangeCoin coin = coinService.findBySymbol(symbol);
        coin.setCurrentTime(Calendar.getInstance().getTimeInMillis());
        return coin;
    }

    /**
     * Ambil ringkasan data pasar aset
     * @return
     */
    @RequestMapping("symbol-thumb")
    public List<CoinThumb> findSymbolThumb(){
        List<ExchangeCoin> coins = coinService.findAllVisible();
        List<CoinThumb> thumbs = new ArrayList<>();
        for(ExchangeCoin coin:coins){
            CoinProcessor processor = coinProcessorFactory.getProcessor(coin.getSymbol());
            if (processor == null) continue;
            CoinThumb thumb = processor.getThumb();
            thumb.setZone(coin.getZone());
            thumbs.add(thumb);
        }
        return thumbs;
    }

    @GetMapping("indicative-spot")
    public JSONArray indicativeSpot() {
        Map<String, JsonNode> rates = new HashMap<>();
        for (JsonNode row : htxSpotService.indicativeTickers()) {
            rates.put(row.path("symbol").asText(), row);
        }
        JSONArray result = new JSONArray();
        for (ExchangeCoin coin : coinService.findAllVisible()) {
            String symbol = coin.getSymbol();
            if (symbol == null || !symbol.matches("[A-Z0-9]{1,20}/USDT")) continue;
            String pair = symbol.replace("/", "").toLowerCase(Locale.ROOT);
            JsonNode row = rates.get(pair);
            if (row == null) continue;
            JSONObject quote = indicativeQuote(symbol, row, coin.getExchangeable() == 1);
            if (quote != null) {
                quote.put("trend", htxSpotService.indicativeTrend(pair));
                result.add(quote);
            }
        }
        return result;
    }

    static JSONObject indicativeQuote(String symbol, JsonNode row, boolean exchangeable) {
        for (String field : Arrays.asList("open", "close", "low", "high", "amount", "vol")) {
            JsonNode value = row.path(field);
            if (!value.isNumber() || !Double.isFinite(value.doubleValue()) || Math.abs((long) value.decimalValue().scale()) > 32) return null;
        }
        BigDecimal open = row.path("open").decimalValue(), close = row.path("close").decimalValue();
        BigDecimal low = row.path("low").decimalValue(), high = row.path("high").decimalValue();
        BigDecimal volume = row.path("amount").decimalValue(), turnover = row.path("vol").decimalValue();
        if (open.signum() <= 0 || low.signum() <= 0 || close.compareTo(low) < 0 || close.compareTo(high) > 0
                || open.compareTo(low) < 0 || open.compareTo(high) > 0 || volume.signum() < 0 || turnover.signum() < 0) return null;
        JSONObject quote = new JSONObject();
        quote.put("symbol", symbol);
        quote.put("close", close);
        quote.put("chg", close.subtract(open).divide(open, 12, java.math.RoundingMode.HALF_UP));
        quote.put("high", high);
        quote.put("low", low);
        quote.put("volume", volume);
        quote.put("turnover", turnover);
        quote.put("source", "HTX");
        quote.put("exchangeable", exchangeable);
        return quote;
    }

    @RequestMapping("symbol-thumb-trend")
    public JSONArray findSymbolThumbWithTrend(){
        List<ExchangeCoin> coins = coinService.findAllVisible();
        //List<CoinThumb> thumbs = new ArrayList<>();
        Calendar calendar = Calendar.getInstance();
        //Atur nilai detik dan mikrodetik ke 0
        calendar.set(Calendar.SECOND,0);
        calendar.set(Calendar.MILLISECOND,0);
        calendar.set(Calendar.MINUTE,0);
        long nowTime = calendar.getTimeInMillis();
        calendar.add(Calendar.HOUR_OF_DAY,-24);
        JSONArray array = new JSONArray();
        long firstTimeOfToday = calendar.getTimeInMillis();
        for(ExchangeCoin coin:coins){
            CoinProcessor processor = coinProcessorFactory.getProcessor(coin.getSymbol());
            if (processor == null) continue;
            CoinThumb thumb = processor.getThumb();
            JSONObject json = (JSONObject) JSON.toJSON(thumb);
            json.put("zone",coin.getZone());
            List<KLine> lines = marketService.findAllKLine(thumb.getSymbol(),firstTimeOfToday,nowTime,"1hour");
            JSONArray trend = new JSONArray();
            for(KLine line:lines){
                trend.add(line.getClosePrice());
            }
            json.put("trend",trend);
            array.add(json);
        }
        return array;
    }

    @GetMapping(value = "history", params = "source=htx-spot", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ObjectNode> htxSpotHistory(
            @RequestParam("symbol") String symbol, @RequestParam("from") long from,
            @RequestParam("to") long to, @RequestParam("resolution") String resolution) {
        return htxSpotService.history(symbol, from, to, resolution);
    }

    /** Ambil riwayat candlestick aset */
    @RequestMapping(value = "history", params = "source!=htx-spot")
    public JSONArray findKHistory(String symbol,long from,long to,String resolution){
        String period = "";
        if(resolution.endsWith("H") || resolution.endsWith("h")){
            period = resolution.substring(0,resolution.length()-1) + "hour";
        }
        else if(resolution.endsWith("D") || resolution.endsWith("d")){
            period = resolution.substring(0,resolution.length()-1) + "day";
        }
        else if(resolution.endsWith("W") || resolution.endsWith("w")){
            period = resolution.substring(0,resolution.length()-1) + "week";
        }
        else if(resolution.endsWith("M") || resolution.endsWith("m")){
            period = resolution.substring(0,resolution.length()-1) + "month";
        }
        else{
            Integer val = Integer.parseInt(resolution);
            if(val < 60) {
                period = resolution + "min";
            }
            else {
                period = (val/60) + "hour";
            }
        }
        List<KLine> list = marketService.findAllKLine(symbol,from,to,period);

        JSONArray array = new JSONArray();
        boolean startFlag = false;
        KLine temKline = null;
        for(KLine item:list){
        	// Saring candlestick pada awal deret data aset yang harga pembukaan atau penutupannya 0
        	if(!startFlag && item.getOpenPrice().compareTo(BigDecimal.ZERO) == 0) {
        		continue;
        	}else {
        		startFlag = true;
        	}
        	// Jika ada nilai 0 di tengah deret, tangani nilai tersebut
        	if(item.getOpenPrice().compareTo(BigDecimal.ZERO) == 0) {
        		item.setOpenPrice(temKline.getClosePrice());
        		item.setClosePrice(temKline.getClosePrice());
        		item.setHighestPrice(temKline.getClosePrice());
        		item.setLowestPrice(temKline.getClosePrice());
        	}
            JSONArray group = new JSONArray();
            group.add(0,item.getTime());
            group.add(1,item.getOpenPrice());
            group.add(2,item.getHighestPrice());
            group.add(3,item.getLowestPrice());
            group.add(4,item.getClosePrice());
            group.add(5,item.getVolume());
            array.add(group);
            
            temKline = item;
        }
        return array;
    }

    /**
     * Cari catatan eksekusi terbaru
     * @param symbol Simbol pasangan perdagangan
     * @param size Jumlah maksimum catatan yang dikembalikan
     * @return
     */
    @RequestMapping("latest-trade")
    public List<ExchangeTrade> latestTrade(String symbol, int size){
        return exchangeTradeService.findLatest(symbol,size);
    }

    @GetMapping(value = "/htx-spot", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ObjectNode> htxSpot(@RequestParam(value = "symbol", required = false) String symbol) {
        return htxSpotService.snapshot(symbol);
    }

    @RequestMapping("exchange-plate")
    public Map<String,List<TradePlateItem>> findTradePlate(String symbol){
        //URL layanan RPC jarak jauh, dengan satuan aset sebagai akhiran
        String serviceName = "SERVICE-EXCHANGE-TRADE";
        String url = "http://" + serviceName + "/monitor/plate?symbol="+symbol;
        ResponseEntity<HashMap> result = restTemplate.getForEntity(url, HashMap.class);
        return (Map<String, List<TradePlateItem>>) result.getBody();
    }


    @RequestMapping("exchange-plate-mini")
    public Map<String,JSONObject> findTradePlateMini(String symbol){
        //URL layanan RPC jarak jauh, dengan satuan aset sebagai akhiran
        String serviceName = "SERVICE-EXCHANGE-TRADE";
        String url = "http://" + serviceName + "/monitor/plate-mini?symbol="+symbol;
        ResponseEntity<HashMap> result = restTemplate.getForEntity(url, HashMap.class);
        return (Map<String, JSONObject>) result.getBody();
    }


    @RequestMapping("exchange-plate-full")
    public Map<String,JSONObject> findTradePlateFull(String symbol){
        //URL layanan RPC jarak jauh, dengan satuan aset sebagai akhiran
        String serviceName = "SERVICE-EXCHANGE-TRADE";
        String url = "http://" + serviceName + "/monitor/plate-full?symbol="+symbol;
        ResponseEntity<HashMap> result = restTemplate.getForEntity(url, HashMap.class);
        return (Map<String,JSONObject>) result.getBody();
    }

    @GetMapping("add_dcitionary/{bond}/{value}")
    public MessageResult addDcitionaryForAdmin(@PathVariable("bond") String bond,@PathVariable("value") String value){
        log.info(">>>>Data tabel referensi telah diubah>>>Memperbarui data di cache>>>>>bond>"+bond+">>>>>value>>"+value);
        String key = SysConstant.DATA_DICTIONARY_BOUND_KEY+bond;
        ValueOperations valueOperations = redisTemplate.opsForValue();
        Object bondvalue =valueOperations.get(key );
        if(bondvalue==null){
            log.info(">>>>>>Tidak ada data di cache>>>>>");
            valueOperations.set(key,value);
        }else{
           log.info(">>>>Data tersedia di cache>>>");
           valueOperations.getOperations().delete(key);
           valueOperations.set(key,value);
        }
        MessageResult re = new MessageResult();
        re.setCode(0);
        re.setMessage("success");
        return re;
    }

    /**
     * Garis tren BTC/USDT
     * @return
     */
    @RequestMapping("/btc/trend")
    public MessageResult btcTrend() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.SECOND,0);
        calendar.set(Calendar.MILLISECOND,0);
        calendar.set(Calendar.MINUTE,0);
        long nowTime = calendar.getTimeInMillis();
        calendar.add(Calendar.HOUR_OF_DAY,-24);

        JSONArray array = new JSONArray();
        long firstTimeOfToday = calendar.getTimeInMillis();

        List<KLine> lines = marketService.findAllKLine("BTC/USDT",firstTimeOfToday,nowTime,"5min");
        JSONArray trend = new JSONArray();
        for(KLine line:lines){
            trend.add(line.getClosePrice());
        }
        MessageResult re = new MessageResult();
        re.setCode(0);
        re.setData(trend);
        re.setMessage("success");
        return re;
    }

}

package com.rasio.swap.trading.engine;

import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.core.entity.ContractOrderEntrustStatus;
import com.rasio.swap.core.entity.ContractOrderEntrustType;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.ContractOrderType;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.swap.core.entity.TradePlate;
import com.rasio.swap.core.entity.TradePlateItem;

import com.alibaba.fastjson.JSON;
import com.rasio.shared.constant.TransactionType;

import com.rasio.swap.trading.handler.MarketHandler;
import com.rasio.swap.trading.job.ExchangePushJob;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import com.rasio.swap.trading.service.SwapFundsService;
import com.rasio.shared.util.DateUtil;
import com.rasio.swap.core.util.GeneratorUtil;
import com.rasio.shared.util.MessageResult;
import com.mysql.cj.x.protobuf.MysqlxCrud;
import org.java_websocket.client.WebSocketClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.ParseException;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Mesin pencocokan kontrak
 */
public class ContractCoinMatch {

    private Logger logger = LoggerFactory.getLogger(ContractCoinMatch.class);

    private String symbol;                                           // Pasangan perdagangan: BTC/USDT
    private String baseSymbol;                                       // Aset kuotasi: USDT
    private String coinSymbol;                                       // Aset dasar: BTC
    private CoinThumb thumb;                                         // Data pasar pasangan perdagangan
    private LinkedList<ContractTrade> lastedTradeList;               // Rincian transaksi terakhir
    private int lastedTradeListSize = 50;

    private static final long MAX_SOURCE_FUTURE_MS = 5_000L;
    private final Object priceLock = new Object();
    // ponytail: one timestamp domain per engine; namespace the watermark before supporting live venue switching.
    private long lastSourceTimeMs;                                  // guarded by priceLock
    private boolean timestampedPrice;                               // guarded by priceLock
    private long lastUpdateTime;                                    // effective timestamp, guarded by priceLock
    private long lastObservedMarkAt;                                // receipt time, guarded by priceLock
    private volatile long staleAfterMs = 30_000L;                    // tm.feed.stale-ms
    private volatile boolean isTriggerComplete = true;               // Apakah pembaruan harga selesai? Digunakan untuk memicu order dan likuidasi.
    private volatile BigDecimal nowPrice = BigDecimal.ZERO;          // Harga terbaru saat ini

    private ContractCoinService contractCoinService;                  // Layanan aset kontrak
    private ContractOrderEntrustService contractOrderEntrustService;  // Layanan order kontrak
    private MemberTransactionService memberTransactionService;
    private MemberContractWalletService memberContractWalletService;
    private SwapFundsService swapFundsService;                       // f5c: a fired plan open pulls from spot (option 3a)
    private MemberWalletService memberWalletService;
    private SharedUsdtFuturesService sharedUsdtFuturesService;
    private volatile ContractCoin contractCoin;
    private volatile boolean pooled;
    private volatile ThreadPoolExecutor pooledWorker;
    private static final int POOLED_SWEEP_BATCH = 64;
    private long lastPooledMember; // only the pair's worker touches the cursor

    private List<ContractOrderEntrust> contractOrderEntrustList = new ArrayList<>();      // Daftar order (order bersyarat)
    private List<MemberContractWallet> memberContractWalletList = new ArrayList<>();      // Informasi posisi pengguna

    private List<MarketHandler> handlers;                             // Pemroses data pasar, ringkasan, dan sebagainya
    private ExchangePushJob exchangePushJob;                          // Tugas pengiriman notifikasi

    //Informasi order book sisi jual
    private TradePlate sellTradePlate;
    //Informasi order book sisi beli
    private TradePlate buyTradePlate;

    private volatile boolean isStarted = false;                       // Apakah persiapan awal sudah selesai? Saat inisialisasi, ambil order yang belum diproses dari basis data. Pemrosesan baru diizinkan setelah pengambilan selesai.

    private LinkedList<ContractOrderEntrust> openOrderList = new LinkedList<ContractOrderEntrust>(); // Order pembukaan posisi
    private LinkedList<ContractOrderEntrust> closeOrderList = new LinkedList<ContractOrderEntrust>(); // Order penutupan posisi

    private LinkedList<ContractOrderEntrust> openOrderSpotList = new LinkedList<ContractOrderEntrust>(); // Order take profit/stop loss untuk pembukaan posisi
    private LinkedList<ContractOrderEntrust> closeOrderSpotList = new LinkedList<ContractOrderEntrust>(); // Order take profit/stop loss untuk penutupan posisi

    /**
     * Konstruktor
     * @param symbol
     */
    public ContractCoinMatch(String symbol) {
        this.symbol = symbol;
        this.coinSymbol = symbol.split("/")[0];
        this.baseSymbol = symbol.split("/")[1];
        this.handlers = new ArrayList<>();
        this.lastedTradeList = new LinkedList<>();
        this.buyTradePlate = new TradePlate(symbol, ContractOrderDirection.BUY);
        this.sellTradePlate = new TradePlate(symbol, ContractOrderDirection.SELL);
        // Inisialisasi data pasar
        this.initializeThumb();
    }

    public void trade(ContractOrderEntrust order) throws ParseException {
        if (!this.isStarted || order == null) return;
        if(!symbol.equalsIgnoreCase(order.getSymbol())){
            logger.info("unsupported symbol,coin={},base={}", order.getCoinSymbol(), order.getBaseSymbol());
            return ;
        }
        if (pooled) {
            schedulePooledSweep(); // Kafka is a wakeup, not authoritative order state.
            return;
        }
        if(order.getVolume().compareTo(BigDecimal.ZERO) <=0 || order.getVolume().subtract(order.getTradedVolume()).compareTo(BigDecimal.ZERO)<=0){
            return ;
        }
        if(order.getEntrustType() == ContractOrderEntrustType.OPEN) { // Buka posisi
            if(order.getType() == ContractOrderType.MARKET_PRICE) { // Order pasar, langsung dieksekusi
                this.dealOpenOrder(order);
            }else if(order.getType() == ContractOrderType.LIMIT_PRICE) { // Limit
                // swaphours B: a crossing limit fills at once only while the market is open; closed = it rests
                if(isMarketOpen() && (order.getDirection() == ContractOrderDirection.BUY && order.getEntrustPrice().compareTo(nowPrice) >= 0
                        || order.getDirection() == ContractOrderDirection.SELL && order.getEntrustPrice().compareTo(nowPrice) <= 0)){ // Jika harga penawaran melebihi harga saat ini, langsung eksekusi
                    this.dealOpenOrder(order);
                }else{
                    // Masukkan ke daftar
                    synchronized (openOrderList) {
                        logger.info("Order pembukaan posisi masuk antrean pemantauan");
                        openOrderList.addLast(order);
                    }
                }
            }else if(order.getType() == ContractOrderType.SPOT_LIMIT) { // Order bersyarat
                synchronized (openOrderSpotList) {
                    logger.info("Order bersyarat untuk membuka posisi masuk antrean pemantauan");
                    openOrderSpotList.add(order);
                }
            }
        }else if(order.getEntrustType() == ContractOrderEntrustType.CLOSE) { // Tutup posisi
            if(order.getType() == ContractOrderType.MARKET_PRICE) { // Order pasar, langsung dieksekusi
                this.dealCloseOrder(order);
            }else if(order.getType() == ContractOrderType.LIMIT_PRICE) { // Limit
                if(isMarketOpen() && (order.getDirection() == ContractOrderDirection.BUY && order.getEntrustPrice().compareTo(nowPrice) > 0
                        || order.getDirection() == ContractOrderDirection.SELL && order.getEntrustPrice().compareTo(nowPrice) < 0)){ // Jika harga penawaran melebihi harga saat ini, langsung eksekusi
                    this.dealCloseOrder(order);
                }else{
                    // Masukkan ke daftar
                    synchronized (closeOrderList) {
                        logger.info("Order penutupan posisi masuk antrean pemantauan");
                        closeOrderList.addLast(order);
                    }
                }
            }else if(order.getType() == ContractOrderType.SPOT_LIMIT) { // Order bersyarat
                synchronized (closeOrderSpotList) {
                    logger.info("Order bersyarat untuk menutup posisi masuk antrean pemantauan");
                    closeOrderSpotList.add(order);
                }
            }
        }
    }

    /**
     * Eksekusi order pembukaan posisi
     * @param order
     */
    public void dealOpenOrder(ContractOrderEntrust order){
        if (pooled) return;
        logger.info("Mengeksekusi order pembukaan posisi");
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(order.getMemberId(), contractCoin);
        // Potong biaya perdagangan dari aset yang dibekukan
        memberContractWalletService.decreaseUsdtFrozen(memberContractWallet.getId(), order.getOpenFee());
        // Tambahkan pendapatan biaya perdagangan untuk pasangan kontrak
        contractCoinService.increaseTotalOpenFee(contractCoin.getId(), order.getOpenFee());
        // Tangani biaya perdagangan secara terpusat
        handleFee(order.getMemberId(), order.getOpenFee());
        // Tambahkan catatan perubahan aset
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setFee(BigDecimal.ZERO);
        memberTransaction.setAmount(BigDecimal.ZERO.subtract(order.getOpenFee()));
        memberTransaction.setMemberId(order.getMemberId());
        memberTransaction.setSymbol(contractCoin.getSymbol().split("/")[1]);
        memberTransaction.setType(TransactionType.CONTRACT_FEE);
        memberTransaction.setCreateTime(DateUtil.getCurrentDate());
        memberTransaction.setRealFee("0");
        memberTransaction.setDiscountFee("0");
        memberTransaction = memberTransactionService.save(memberTransaction);

        // Buka posisi long: potong dana jaminan dan pindahkan ke akun dana jaminan posisi long (saldo yang dibekukan juga berkurang)
        if (order.getDirection() == ContractOrderDirection.BUY) {
            memberContractWalletService.increaseUsdtBuyPrincipalAmountWithFrozen(memberContractWallet.getId(), order.getPrincipalAmount());
        }
        // Buka posisi short: potong dana jaminan dan pindahkan ke akun dana jaminan posisi short (saldo tersedia juga berkurang)
        if (order.getDirection() == ContractOrderDirection.SELL) {
            memberContractWalletService.increaseUsdtSellPrincipalAmountWithFrozen(memberContractWallet.getId(), order.getPrincipalAmount());
        }
        // Hitung harga pembukaan (slippage > untuk order pasar)
        BigDecimal openPrice = BigDecimal.ZERO;
        openPrice = nowPrice;
        if (order.getDirection() == ContractOrderDirection.BUY) { // Beli untuk membuka posisi long: hitung slippage, lalu eksekusi pada harga yang lebih tinggi
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                openPrice = nowPrice.add(nowPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                openPrice = nowPrice.add(contractCoin.getSpread());
            }
        } else { // Jual untuk membuka posisi short: hitung slippage, lalu eksekusi pada harga yang lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                openPrice = nowPrice.subtract(nowPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                openPrice = nowPrice.subtract(contractCoin.getSpread());
            }
        }

        // Hitung harga pembukaan rata-rata dan perbarui harga rata-rata posisi
        // (Jumlah kontrak posisi saat ini * harga rata-rata posisi + jumlah kontrak dalam order * harga eksekusi) / (jumlah kontrak posisi saat ini + jumlah kontrak dalam order)
        BigDecimal avaPrice = BigDecimal.ZERO;
        if (order.getDirection() == ContractOrderDirection.BUY) {
            avaPrice = memberContractWallet.getUsdtBuyPosition().multiply(memberContractWallet.getUsdtBuyPrice()).add(order.getVolume().multiply(openPrice)).divide(memberContractWallet.getUsdtBuyPosition().add(order.getVolume()), 8, BigDecimal.ROUND_DOWN);
            // Perbarui harga rata-rata dan jumlah kontrak posisi long
            memberContractWalletService.updateUsdtBuyPriceAndPosition(memberContractWallet.getId(), avaPrice, order.getVolume());
        } else {
            avaPrice = memberContractWallet.getUsdtSellPosition().multiply(memberContractWallet.getUsdtSellPrice()).add(order.getVolume().multiply(openPrice)).divide(memberContractWallet.getUsdtSellPosition().add(order.getVolume()), 8, BigDecimal.ROUND_DOWN);
            // Perbarui harga rata-rata dan jumlah kontrak posisi short
            memberContractWalletService.updateUsdtSellPriceAndPosition(memberContractWallet.getId(), avaPrice, order.getVolume());
        }

        if(memberContractWallet.getUsdtShareNumber().compareTo(order.getShareNumber()) != 0) {
            memberContractWalletService.updateShareNumber(memberContractWallet.getId(), order.getShareNumber());
        }
        // f5c: TP / SL chosen at placement now belong to the position (a level > 0 replaces the position's)
        if (Tpsl.set(order.getTpPrice()) || Tpsl.set(order.getSlPrice())) {
            memberContractWalletService.attachTpsl(memberContractWallet.getId(), order.getDirection() == ContractOrderDirection.BUY,
                    Tpsl.set(order.getTpPrice()) ? order.getTpPrice() : BigDecimal.ZERO, Tpsl.set(order.getSlPrice()) ? order.getSlPrice() : BigDecimal.ZERO);
        }
        order.setStatus(ContractOrderEntrustStatus.ENTRUST_SUCCESS); // Status order: sudah tereksekusi
        order.setTradedVolume(order.getVolume()); // Tetapkan jumlah yang sudah diperdagangkan
        order.setTradedPrice(openPrice);
        ContractOrderEntrust entrusyObj = contractOrderEntrustService.save(order);

        // Sinkronkan data posisi pengguna terbaru
        memberWalletChange(memberContractWallet.getId());
        //syncMemberPosition();
    }

    /**
     * Eksekusi order penutupan posisi
     * @param order
     */
    public void dealCloseOrder(ContractOrderEntrust order) {
        if (pooled) return;
        logger.info("Mengeksekusi order penutupan posisi");
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(order.getMemberId(), contractCoin);
        // Hitung harga eksekusi setelah slippage (gunakan harga ini untuk order pasar)
        BigDecimal dealPrice = nowPrice;
        if (order.getDirection() == ContractOrderDirection.BUY) { // Beli untuk menutup posisi short: hitung slippage, harga lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                dealPrice = nowPrice.add(nowPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                dealPrice = nowPrice.add(contractCoin.getSpread());
            }
        } else { // Jual untuk membuka posisi short: hitung slippage, lalu eksekusi pada harga yang lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                dealPrice = nowPrice.subtract(nowPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                dealPrice = nowPrice.subtract(contractCoin.getSpread());
            }
        }

        if (order.getDirection() == ContractOrderDirection.BUY) { // Beli untuk menutup posisi short
            // Tutup posisi short - Rumus hasil posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (jumlah posisi tersedia + jumlah posisi dibekukan) * nilai nominal kontrak
            // Hitung laba/rugi
//            BigDecimal pL = BigDecimal.ONE.subtract(dealPrice.divide(memberContractWallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_DOWN)).multiply(order.getVolume()).multiply(memberContractWallet.getUsdtShareNumber());
            BigDecimal pL = memberContractWallet.getUsdtSellPrice().subtract(dealPrice).multiply(order.getVolume()).multiply(memberContractWallet.getUsdtShareNumber());
            // Hitung dana jaminan yang harus dipotong (jumlah posisi yang ditutup / total posisi * total dana jaminan)
            BigDecimal principalAmount = order.getPrincipalAmount();
            // Hitung biaya penutupan posisi
            BigDecimal closeFee = principalAmount.multiply(contractCoin.getCloseFee());

            // Kurangi jumlah posisi short pengguna yang dibekukan beserta dana jaminan terkait
            memberContractWalletService.decreaseUsdtFrozenSellPositionAndPrincipalAmount(memberContractWallet.getId(), order.getVolume(), principalAmount);
            // Tambah saldo pengguna
            memberContractWalletService.increaseUsdtBalance(memberContractWallet.getId(), principalAmount.add(pL).subtract(closeFee));
            // Tambahkan biaya penutupan posisi ke pendapatan platform
            contractCoinService.increaseTotalCloseFee(contractCoin.getId(), closeFee);
            // Tangani biaya perdagangan secara terpusat
            handleFee(memberContractWallet.getMemberId(), closeFee);
            // Tetapkan status order
            order.setStatus(ContractOrderEntrustStatus.ENTRUST_SUCCESS);
            order.setTradedVolume(order.getVolume());
            order.setTradedPrice(dealPrice);
            order.setProfitAndLoss(pL);
            order.setCloseFee(closeFee);
            ContractOrderEntrust entrusyObj = contractOrderEntrustService.save(order);

            // Perbarui laba rugi platform untuk pasangan kontrak / perbarui laba rugi akun pengguna
            if (pL.compareTo(BigDecimal.ZERO) > 0){
                memberContractWalletService.increaseUsdtProfit(memberContractWallet.getId(), pL);
                contractCoinService.increaseTotalLoss(contractCoin.getId(), pL); // Jika pengguna untung, platform rugi
            }
            if (pL.compareTo(BigDecimal.ZERO) < 0){
                memberContractWalletService.increaseUsdtLoss(memberContractWallet.getId(), BigDecimal.ZERO.subtract(pL));
                contractCoinService.increaseTotalProfit(contractCoin.getId(), BigDecimal.ZERO.subtract(pL)); // Jika pengguna rugi, platform untung
            }

            // Tangani laba rugi pengguna secara terpusat
            handlePl(memberContractWallet.getMemberId(), pL);

        } else { // Jual untuk menutup posisi long
            // Tutup posisi long - Rumus hasil posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (jumlah posisi tersedia + jumlah posisi dibekukan) * nilai nominal kontrak
            // Hitung laba/rugi
//            BigDecimal pL = dealPrice.divide(memberContractWallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(order.getVolume()).multiply(memberContractWallet.getUsdtShareNumber());
            BigDecimal pL = dealPrice.subtract(memberContractWallet.getUsdtBuyPrice()).multiply(order.getVolume()).multiply(memberContractWallet.getUsdtShareNumber());
            // Hitung dana jaminan yang harus dipotong (jumlah posisi yang ditutup / total posisi * total dana jaminan)
            BigDecimal principalAmount = order.getPrincipalAmount();
            // Hitung biaya penutupan posisi
            BigDecimal closeFee = principalAmount.multiply(contractCoin.getCloseFee());
            logger.info("=======> pl{},closeFee{}",pL,closeFee);
            // Kurangi jumlah posisi long pengguna dan dana jaminannya
            memberContractWalletService.decreaseUsdtFrozenBuyPositionAndPrincipalAmount(memberContractWallet.getId(), order.getVolume(), principalAmount);
            // Tambah saldo pengguna
            memberContractWalletService.increaseUsdtBalance(memberContractWallet.getId(), principalAmount.add(pL).subtract(closeFee));
            // Tambahkan biaya penutupan posisi ke pendapatan platform
            contractCoinService.increaseTotalCloseFee(contractCoin.getId(), closeFee);
            // Tangani biaya perdagangan secara terpusat
            handleFee(memberContractWallet.getMemberId(), closeFee);

            if(memberContractWallet.getUsdtShareNumber().compareTo(order.getShareNumber()) != 0) {
                memberContractWalletService.updateShareNumber(memberContractWallet.getId(), order.getShareNumber());
            }
            // Tetapkan status order
            order.setStatus(ContractOrderEntrustStatus.ENTRUST_SUCCESS);
            order.setTradedVolume(order.getVolume());
            order.setTradedPrice(dealPrice);
            order.setCloseFee(closeFee);
            order.setProfitAndLoss(pL);
            logger.info("=======> order::{}",JSON.toJSONString(order));
            ContractOrderEntrust entrusyObj = contractOrderEntrustService.save(order);

            // Perbarui laba rugi platform untuk pasangan kontrak / perbarui laba rugi akun pengguna
            if (pL.compareTo(BigDecimal.ZERO) > 0){
                memberContractWalletService.increaseUsdtProfit(memberContractWallet.getId(), pL);
                contractCoinService.increaseTotalLoss(contractCoin.getId(), pL); // Jika pengguna untung, platform rugi
            }
            if (pL.compareTo(BigDecimal.ZERO) < 0){
                memberContractWalletService.increaseUsdtLoss(memberContractWallet.getId(), BigDecimal.ZERO.subtract(pL));
                contractCoinService.increaseTotalProfit(contractCoin.getId(), BigDecimal.ZERO.subtract(pL)); // Jika pengguna rugi, platform untung
            }

            // Tangani laba rugi pengguna secara terpusat
            handlePl(memberContractWallet.getMemberId(), pL);
        }

        // f5c: a side closed to zero (user, TP/SL or plan close) keeps no TP/SL
        memberContractWalletService.clearTpslIfFlat(memberContractWallet.getId());
        // Sinkronkan data posisi pengguna terbaru
        memberWalletChange(memberContractWallet.getId());
    }

    /**
     * Jalankan mesin pencocokan dan muat order yang belum diproses
     */
    public void run(){
        logger.info(symbol + " Mesin kontrak dimulai, memuat order dari basis data...");
        contractCoin = contractCoinService.findBySymbol(symbol);
        if(contractCoin == null) {
            logger.info(symbol + ": Mesin gagal dimulai karena pasangan perdagangan kontrak tidak ditemukan");
            return;
        }
        // ponytail: pool activation is fixed at boot; live cutover would require draining the legacy engine.
        pooled = sharedUsdtFuturesService != null && sharedUsdtFuturesService.handles(contractCoin);
        if (pooled) {
            pooledWorker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1), task -> {
                Thread thread = new Thread(task, "futures-risk-" + coinSymbol);
                thread.setDaemon(true);
                return thread;
            });
            isStarted = true;
            return;
        }
        // Cari order di basis data dan muat ke daftar
        contractOrderEntrustList = contractOrderEntrustService.loadUnMatchOrders(contractCoin.getId());
        if(contractOrderEntrustList != null && contractOrderEntrustList.size() > 0) {
            logger.info(contractCoin.getSymbol() + ": Memuat order, jumlah: " + contractOrderEntrustList.size());
            for (ContractOrderEntrust item : contractOrderEntrustList) {
                if (item.getEntrustType() == ContractOrderEntrustType.OPEN) { // Order pembukaan posisi
                    if (item.getType() == ContractOrderType.SPOT_LIMIT) { // Order bersyarat (order take profit/stop loss)
                        openOrderSpotList.add(item);
                    } else {
                        openOrderList.add(item);
                    }
                } else { // Order penutupan posisi
                    if (item.getType() == ContractOrderType.SPOT_LIMIT) { // Order bersyarat (order take profit/stop loss)
                        closeOrderSpotList.add(item);
                    } else {
                        closeOrderList.add(item);
                    }
                }
            }
        }
        // Muat informasi posisi pengguna
        this.syncMemberPosition();
        this.isStarted = true;
    }

    /**
     * Perbarui order book (sisi beli dan jual; WebSocket Huobi menyediakan 20 entri)
     * @param buyPlateItems
     * @param sellPlateItems
     */
    public void refreshPlate(List<TradePlateItem> buyPlateItems, List<TradePlateItem> sellPlateItems) {
        if(!this.isStarted) return;

        this.buyTradePlate.setItems(buyPlateItems);
        this.sellTradePlate.setItems(sellPlateItems);

        this.exchangePushJob.addPlates(symbol, sellTradePlate);
        this.exchangePushJob.addPlates(symbol, buyTradePlate);

//        logger.info("{} Pembaruan order book: jumlah entri sisi beli-{}, jumlah entri sisi jual-{}", symbol, buyPlateItems.size(), sellPlateItems.size());
    }

    /**
     * Perbarui data pasar
     * @param thumb
     */
    public void refreshThumb(CoinThumb thumb) {
        if (!isStarted || thumb == null) return;
        BigDecimal close = thumb.getClose();
        if (close == null || close.signum() <= 0) return;
        BigDecimal open = thumb.getOpen();
        // ponytail: report neutral change without an open; use historical data if a fallback open is needed.
        if (open == null || open.signum() <= 0) open = close;

        this.thumb.setHigh(thumb.getHigh());
        this.thumb.setLow(thumb.getLow());
        this.thumb.setOpen(open);
        this.thumb.setClose(close);
        this.thumb.setTurnover(thumb.getTurnover());
        this.thumb.setVolume(thumb.getVolume());
        this.thumb.setUsdRate(close);
        // Hitung perubahan (nilai dan rasio perubahan; rasio dapat bernilai negatif)
        this.thumb.setChange(close.subtract(open));
        this.thumb.setChg(this.thumb.getChange().divide(open, 4, RoundingMode.UP));

        // Kirim data pasar
        handleCoinThumb();
    }

    /**
     * Perbarui harga
     * Pembaruan harga mencakup pemeriksaan order bersyarat, take profit, stop loss, dan likuidasi; proses ini memerlukan waktu
     * @param newPrice
     */
    public void refreshPrice(BigDecimal newPrice) {
        refreshPriceInternal(newPrice, 0L);
    }

    /** Accept only fresh, strictly newer source-timed marks (epoch milliseconds). Use one price feed per engine. */
    public void refreshPrice(BigDecimal price, long sourceTimeMs) {
        if (sourceTimeMs > 0) refreshPriceInternal(price, sourceTimeMs);
    }

    private void refreshPriceInternal(BigDecimal newPrice, long sourceTimeMs) {
        if (newPrice == null || newPrice.signum() <= 0) return;
        logger.debug("{} harga terbaru: {}", this.symbol, newPrice);
        boolean dispatchPool;
        boolean processLegacy;
        synchronized (priceLock) {
            if (!isStarted) return;
            dispatchPool = pooled;
            if (!dispatchPool && !isTriggerComplete) {
                // ponytail: drop busy legacy ticks as before; coalesce if sustained load drops too many.
                logger.info("{} tugas sebelumnya belum selesai: {}", this.symbol, isTriggerComplete);
                return;
            }
            long receivedAt = System.currentTimeMillis();
            boolean fromSource = sourceTimeMs > 0;
            if (dispatchPool && !fromSource) return; // pooled collateral requires a source-timed observation
            // Retain raw time for ordering; clamp future marks to receipt time for freshness.
            long effectiveTime = fromSource ? Math.min(sourceTimeMs, receivedAt) : receivedAt;
            if (fromSource) {
                if (sourceTimeMs <= lastSourceTimeMs || sourceTimeMs - receivedAt > MAX_SOURCE_FUTURE_MS
                        || receivedAt - effectiveTime > staleAfterMs) return;
                lastSourceTimeMs = sourceTimeMs;
            }
            boolean priceChanged = nowPrice.compareTo(newPrice) != 0;
            // A newer mark can recover from stale with the same price, including a crossing order left resting.
            boolean recovered = !dispatchPool && fromSource && isPriceStale(receivedAt);
            if (priceChanged) nowPrice = newPrice;
            timestampedPrice = fromSource;
            lastUpdateTime = effectiveTime;
            lastObservedMarkAt = receivedAt;
            processLegacy = !dispatchPool && (priceChanged || recovered);
            if (processLegacy) isTriggerComplete = false;
        }
        try {
            // Publish and evaluate only after releasing the price lock.
            if ((dispatchPool || sourceTimeMs > 0) && exchangePushJob != null) exchangePushJob.addThumb(symbol, getThumb());
            if (dispatchPool) schedulePooledSweep();
            else if (processLegacy) process(newPrice);
        } finally {
            if (processLegacy) isTriggerComplete = true;
        }
    }

    private void schedulePooledSweep() {
        ThreadPoolExecutor worker = pooledWorker;
        if (worker == null || !worker.getQueue().isEmpty()) return;
        try {
            worker.execute(this::advancePooledCandidates);
        } catch (RejectedExecutionException ignored) {
            // One running batch and one queued wakeup are enough. The next batch reads current DB state and marks.
        }
    }

    private void advancePooledCandidates() {
        ContractCoin coin = contractCoin;
        List<Long> candidates;
        try {
            candidates = sharedUsdtFuturesService.candidates(coin, lastPooledMember, POOLED_SWEEP_BATCH);
        } catch (RuntimeException e) {
            logger.error("{} pooled candidate selection failed", symbol, e);
            return;
        }
        for (Long memberId : candidates) {
            if (Thread.currentThread().isInterrupted() || isPriceStale()) return;
            lastPooledMember = memberId;
            try {
                sharedUsdtFuturesService.advance(memberId, coin);
            } catch (RuntimeException e) {
                logger.error("{} pooled advance failed for member {}", symbol, memberId, e);
            }
        }
        if (candidates.size() < POOLED_SWEEP_BATCH) lastPooledMember = 0;
        else schedulePooledSweep(); // continue the sweep without waiting for another market event
    }

    public void stopPooledSweep() {
        ThreadPoolExecutor worker = pooledWorker;
        if (worker != null) worker.shutdownNow();
    }

    /**
     * Perbarui detail transaksi
     * @param tradeArrayList
     */
    public void refreshLastedTrade(List<ContractTrade> tradeArrayList) {
        synchronized (lastedTradeList) {
            for (ContractTrade trade : tradeArrayList) {
                if (lastedTradeList.size() > lastedTradeListSize) {
                    this.lastedTradeList.removeLast();
                    this.lastedTradeList.addFirst(trade);
                } else {
                    this.lastedTradeList.addFirst(trade);
                }
            }
//        logger.info("{} Pembaruan tampilan pasar: jumlah-{}", symbol, tradeArrayList.size());
            // Tambahkan detail transaksi
            this.exchangePushJob.addTrades(symbol, tradeArrayList);
        }
    }

    /**
     * Proses order
     * @param newPrice
     */
    public void process(BigDecimal newPrice) {
        if (pooled) return;
        long startTick = System.currentTimeMillis();
        if (isPriceStale(startTick)) {
            logger.warn("{} automatic order processing skipped: price feed stale", symbol);
            return;
        }
        // swaphours B: limit and stop orders rest while closed; liquidation and position TP/SL still run.
        boolean marketOpen = isMarketOpen(clock.getAsLong());
        this.processBlastCheck(newPrice);              // 1. Tangani likuidasi (sebelum TP/SL)
        this.processTpsl(newPrice);                    // f5c: position take-profit / stop-loss
        if (marketOpen) {
            this.processOpenSpotEntrustList(newPrice); // 2. Proses order bersyarat untuk membuka posisi (stop orders)
            this.processCloseSpotEntrustList(newPrice);// 3. Proses order bersyarat untuk menutup posisi
            this.processCloseEntrustList(newPrice);    // 4. Proses order penutupan posisi
            this.processOpenEntrustList(newPrice);     // 5. Proses order pembukaan posisi
        }
        logger.debug("Waktu pemrosesan order: {}", System.currentTimeMillis() - startTick);
    }

    /**
     * f5c: close every position whose TP or SL the price crossed, at market, through the user close path
     * (dealCloseOrder: PnL, close fee, margin release). The claim is one guarded UPDATE that clears both levels and
     * locks the free contracts only while the fired level is still stored, so a position closes once even when two
     * ticks or a stale in-memory copy see the same level. Locked contracts (a pending user close) are left alone.
     */
    public void processTpsl(BigDecimal price) {
        if (pooled) return;
        synchronized (memberContractWalletList) {
            for (MemberContractWallet w : new ArrayList<>(memberContractWalletList)) {
                if (w == null) continue;
                for (boolean isLong : new boolean[]{true, false}) {
                    try {
                        fireTpsl(w, isLong, price);
                    } catch (RuntimeException e) {
                        logger.error("TP/SL check failed, wallet {}", w.getId(), e);
                    }
                }
            }
        }
    }

    boolean fireTpsl(MemberContractWallet w, boolean isLong, BigDecimal price) {
        if (pooled) return false;
        BigDecimal q = isLong ? w.getUsdtBuyPosition() : w.getUsdtSellPosition();
        if (q == null || q.signum() <= 0) return false;
        BigDecimal level = Tpsl.firedLevel(isLong, isLong ? w.getUsdtBuyTp() : w.getUsdtSellTp(), isLong ? w.getUsdtBuySl() : w.getUsdtSellSl(), price);
        if (level == null) return false;
        if (memberContractWalletService.claimTpsl(w.getId(), isLong, q, level) != 1) {
            memberWalletChange(w.getId()); // the copy was stale (level changed or already fired): reload it
            return false;
        }
        logger.info("TP/SL fired: wallet {} {} {} contracts at {} (level {})", w.getId(), isLong ? "long" : "short", q, price, level);
        MemberContractWallet f = memberContractWalletService.findOne(w.getId());
        BigDecimal all = isLong ? f.getUsdtBuyPosition().add(f.getUsdtFrozenBuyPosition()) : f.getUsdtSellPosition().add(f.getUsdtFrozenSellPosition());
        BigDecimal princ = q.divide(all, 8, RoundingMode.HALF_UP).multiply(isLong ? f.getUsdtBuyPrincipalAmount() : f.getUsdtSellPrincipalAmount());
        ContractOrderEntrust o = new ContractOrderEntrust();
        o.setContractId(contractCoin.getId());
        o.setMemberId(w.getMemberId());
        o.setSymbol(contractCoin.getSymbol());
        o.setBaseSymbol(baseSymbol);
        o.setCoinSymbol(coinSymbol);
        o.setDirection(isLong ? ContractOrderDirection.SELL : ContractOrderDirection.BUY);
        o.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        o.setVolume(q);
        o.setTradedVolume(BigDecimal.ZERO);
        o.setTradedPrice(BigDecimal.ZERO);
        o.setPrincipalUnit("USDT");
        o.setPrincipalAmount(princ);
        o.setCreateTime(DateUtil.getTimeMillis());
        o.setType(ContractOrderType.MARKET_PRICE);
        o.setTriggerPrice(level);                 // the TP or SL that fired, shown in the history
        o.setEntrustPrice(BigDecimal.ZERO);
        o.setEntrustType(ContractOrderEntrustType.CLOSE);
        o.setTriggeringTime(DateUtil.getTimeMillis());
        o.setShareNumber(contractCoin.getShareNumber());
        o.setProfitAndLoss(BigDecimal.ZERO);
        o.setPatterns(f.getUsdtPattern());
        o.setCloseFee(princ.multiply(contractCoin.getCloseFee()));
        o.setCurrentPrice(price);
        o.setIsBlast(0);
        o.setIsFromSpot(0);
        o.setStatus(ContractOrderEntrustStatus.ENTRUST_ING);
        dealCloseOrder(contractOrderEntrustService.save(o));
        return true;
    }

    /**
     * Feed liveness without a price tick. Huobi pushes `detail` (the price) only when a trade prints, so a quiet
     * market can go 20-60 s without one, while its book still arrives about every second.
     */
    public void feedAlive() {
        synchronized (priceLock) {
            // The spot book can only confirm a legacy trade price, not a pooled or timestamped mark.
            if (isStarted && !pooled && !timestampedPrice && nowPrice.signum() > 0) lastUpdateTime = System.currentTimeMillis();
        }
    }

    /** True when there is no price yet, or the feed has not confirmed it for more than tm.feed.stale-ms. */
    public boolean isPriceStale(long now) {
        synchronized (priceLock) {
            return nowPrice.signum() <= 0 || Math.max(0L, now - lastUpdateTime) > staleAfterMs;
        }
    }

    public boolean isPriceStale() { return isPriceStale(System.currentTimeMillis()); }

    /** Positive mark observed by asOf, within the TTL from its source time (clamped to receipt) or receipt time. */
    public BigDecimal freshObservedMark(long asOf) {
        synchronized (priceLock) {
            // Depth keepalives can only change lastUpdateTime for untimestamped legacy marks.
            long markTime = timestampedPrice ? lastUpdateTime : lastObservedMarkAt;
            return lastObservedMarkAt > 0 && asOf >= lastObservedMarkAt && nowPrice.signum() > 0
                    && asOf - markTime <= staleAfterMs ? nowPrice : null;
        }
    }

    public void setStaleAfterMs(long ms) { this.staleAfterMs = ms; }

    private volatile java.util.function.LongSupplier clock = System::currentTimeMillis; // swaphours B, tests swap it

    void setClock(java.util.function.LongSupplier clock) { this.clock = clock; }

    /** swaphours B: inside the contract's trading hours (no schedule = always). Reads the engine's contract row. */
    public boolean isMarketOpen(long epochMs) {
        ContractCoin c = contractCoin;
        return c == null || TradingHours.isOpen(c.getTradingHours(), epochMs);
    }

    public boolean isMarketOpen() { return isMarketOpen(clock.getAsLong()); }

    /**
     * Proses order limit untuk membuka posisi
     * @param newPrice
     */
    public void processOpenEntrustList(BigDecimal newPrice) {
        if (pooled) return;
        synchronized (openOrderList) {
            Iterator<ContractOrderEntrust> orderIterator = openOrderList.iterator();
            while ((orderIterator.hasNext())) {
                ContractOrderEntrust order = orderIterator.next();
                if(order.getDirection() == ContractOrderDirection.BUY) { // Order long
                    if(order.getEntrustPrice().compareTo(newPrice) >= 0) {
                        logger.info("[Beli untuk buka long] Eksekusi order terpicu, harga saat ini/harga order: " + newPrice + "/" + order.getEntrustPrice() + ", Order: " + JSON.toJSONString(order));
                        dealOpenOrder(order);
                        orderIterator.remove();
                    }
                }else{ // Order short
                    if(order.getEntrustPrice().compareTo(newPrice) <= 0) {
                        logger.info("[Jual untuk buka short] Eksekusi order terpicu, harga saat ini/harga order: " + newPrice + "/" + order.getEntrustPrice() + ", Order: " + JSON.toJSONString(order));
                        dealOpenOrder(order);
                        orderIterator.remove();
                    }
                }
            }
        }
    }

    /**
     * Proses order limit untuk menutup posisi
     * @param newPrice
     */
    public void processCloseEntrustList(BigDecimal newPrice) {
        if (pooled) return;
        synchronized (closeOrderList) {
            Iterator<ContractOrderEntrust> orderIterator = closeOrderList.iterator();
            while ((orderIterator.hasNext())) {
                ContractOrderEntrust order = orderIterator.next();
                if(order.getDirection() == ContractOrderDirection.BUY){
                    if(order.getEntrustPrice().compareTo(newPrice) >= 0) {
                        logger.info("[Beli untuk tutup short] Eksekusi order terpicu, harga saat ini/harga order: " + newPrice + "/" + order.getEntrustPrice() + ", Order: " + JSON.toJSONString(order));
                        dealCloseOrder(order);
                        orderIterator.remove();
                    }
                }else{
                    if(order.getEntrustPrice().compareTo(newPrice) <= 0) {
                        logger.info("[Jual untuk tutup long] Eksekusi order terpicu, harga saat ini/harga order: " + newPrice + "/" + order.getEntrustPrice() + ", Order: " + JSON.toJSONString(order));
                        dealCloseOrder(order);
                        orderIterator.remove();
                    }
                }
            }
        }
    }

    /**
     * Proses order bersyarat untuk membuka posisi
     * @param newPrice
     */
    /**
     * Plan (stop) open orders. f5c fixes: the margin is re-sized at the trigger price and written to the order (it was
     * left at the placement-time value, so the fill moved a different margin than the one frozen); the freeze and the
     * order's type change are one transaction with the option 3a spot pull (SwapFundsService.openOrder: a 0-row freeze
     * rolls everything back and the order stays pending); a missing trigger price no longer throws.
     * The open check is unchanged (SwapFundsService.shortfall = the old FIXED / CROSSED check), now with spot covering
     * the gap. When spot cannot cover it the order stays pending and is retried on the next tick.
     */
    public void processOpenSpotEntrustList(BigDecimal newPrice) {
        if (pooled) return;
        synchronized (openOrderSpotList) {
            Iterator<ContractOrderEntrust> orderIterator = openOrderSpotList.iterator();
            while ((orderIterator.hasNext())) {
                ContractOrderEntrust order = orderIterator.next();
                if (order.getTriggerPrice() == null || order.getCurrentPrice() == null) continue;
                // 1. Harga pemicu >= harga saat order dipasang: order terpicu ketika harga naik hingga mencapai harga pemicu (Buy Stop); 2. Harga pemicu <= harga saat order dipasang: order terpicu ketika harga turun hingga mencapai harga pemicu (Sell Stop)
                if((order.getTriggerPrice().compareTo(order.getCurrentPrice()) >= 0 && order.getTriggerPrice().compareTo(newPrice) <= 0)
                        || (order.getTriggerPrice().compareTo(order.getCurrentPrice()) <= 0 && order.getTriggerPrice().compareTo(newPrice) >= 0)) {
                    MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(order.getMemberId(), contractCoin);
                    if (wallet == null) continue;
                    BigDecimal leverage = order.getDirection() == ContractOrderDirection.BUY ? wallet.getUsdtBuyLeverage() : wallet.getUsdtSellLeverage();
                    if (leverage == null || leverage.signum() <= 0) continue;
                    // same sizing as OrderController.openOrder: contracts x share x price / leverage, 4 dp ROUND_DOWN
                    BigDecimal principalAmount = order.getVolume().multiply(contractCoin.getShareNumber()).multiply(newPrice).divide(leverage, 4, BigDecimal.ROUND_DOWN);
                    BigDecimal openFee = principalAmount.multiply(contractCoin.getOpenFee());
                    BigDecimal need = principalAmount.add(openFee);
                    BigDecimal pull = SwapFundsService.shortfall(wallet, need, newPrice);
                    MemberWallet spot = null;
                    if (pull.signum() > 0) {
                        spot = memberWalletService.findByCoinUnitAndMemberId("USDT", order.getMemberId());
                        if (spot == null || spot.getBalance().compareTo(pull) < 0) {
                            logger.info("plan open {} not filled: contract wallet + spot USDT short of {}", order.getId(), need);
                            continue;
                        }
                    }
                    ContractOrderType planned = order.getType();
                    BigDecimal plannedPrincipal = order.getPrincipalAmount(), plannedFee = order.getOpenFee();
                    order.setPrincipalAmount(principalAmount);
                    order.setOpenFee(openFee);
                    order.setTriggeringTime(DateUtil.getTimeMillis());
                    order.setType(order.getEntrustPrice() == null || order.getEntrustPrice().signum() == 0 ? ContractOrderType.MARKET_PRICE : ContractOrderType.LIMIT_PRICE);
                    try {
                        swapFundsService.openOrder(order, wallet.getId(), need, spot == null ? null : spot.getId(), pull);
                    } catch (RuntimeException e) {
                        order.setType(planned);
                        order.setPrincipalAmount(plannedPrincipal);
                        order.setOpenFee(plannedFee);
                        logger.info("plan open {} not filled: {}", order.getId(), e.getMessage());
                        continue;
                    }
                    orderIterator.remove(); // funds are frozen and the row says MARKET/LIMIT: never fire it twice
                    try {
                        this.trade(order);
                    } catch (ParseException e) {
                        logger.error("plan open {} triggered but not traded", order.getId(), e);
                    }
                }
            }
        }
    }

    /**
     * Proses order bersyarat untuk menutup posisi
     * @param newPrice
     */
    public void processCloseSpotEntrustList(BigDecimal newPrice) {
        if (pooled) return;
        logger.debug("Mulai memproses order bersyarat penutupan posisi: {}", newPrice);
        synchronized (closeOrderSpotList) {
            Iterator<ContractOrderEntrust> orderIterator = closeOrderSpotList.iterator();

            logger.debug("Memproses daftar order bersyarat penutupan posisi, size: {}", closeOrderSpotList.size());

            while ((orderIterator.hasNext())) {
                ContractOrderEntrust order = orderIterator.next();
                // Ada dua kemungkinan pemicu untuk order bersyarat
                // 1. Jika harga pemicu lebih tinggi daripada harga saat pengguna memasang order, dan kini harga pasar lebih tinggi daripada harga pemicu, berarti harga telah naik melewati pemicu dan order harus dipicu (beli untuk menutup posisi short = stop loss; jual untuk menutup posisi long = take profit)
                // 2. Jika harga pemicu lebih rendah daripada harga saat pengguna memasang order, dan kini harga pasar lebih rendah daripada harga pemicu, berarti harga telah turun melewati pemicu dan order harus dipicu (beli untuk menutup posisi short = take profit; jual untuk menutup posisi long = stop loss)
                logger.info("Memeriksa pemicu order bersyarat penutupan posisi: {} - {} - {}", order.getTriggerPrice(), order.getCurrentPrice(), newPrice);
                if(order.getTriggerPrice()==null){
                    logger.info("Pemeriksaan order bersyarat penutupan posisi: triggerPrice kosong");
                    order.setTriggerPrice(BigDecimal.ZERO);
                }
                if ((order.getTriggerPrice().compareTo(order.getCurrentPrice()) >= 0 && order.getTriggerPrice().compareTo(newPrice) <= 0)
                        || (order.getTriggerPrice().compareTo(order.getCurrentPrice()) <= 0 && order.getTriggerPrice().compareTo(newPrice) >= 0)) {
                    logger.info("Order bersyarat penutupan posisi terpicu: {} - {} - {}", order.getTriggerPrice(), order.getCurrentPrice(), newPrice);
                    MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(order.getMemberId(), contractCoin);
                    // Picu order
                    // f5c: the lock is the guarded UPDATE's answer, not the earlier read (a close that locked nothing
                    // used to settle anyway: unguarded balance credit, guarded position debit)
                    int locked = order.getDirection() == ContractOrderDirection.BUY
                            ? memberContractWalletService.freezeUsdtSellPosition(wallet.getId(), order.getVolume())  // Beli untuk menutup posisi short
                            : memberContractWalletService.freezeUsdtBuyPosition(wallet.getId(), order.getVolume());  // Jual untuk menutup posisi long
                    if (locked != 1) {
                        logger.info("Order bersyarat gagal karena jumlah posisi tidak cukup: " + order.getMemberId() + " - " + order.getId() + " - " + order.getContractOrderEntrustId());
                        continue;
                    }
                    wallet = memberContractWalletService.findOne(wallet.getId());
                    // Picu order
                    if(order.getEntrustPrice().compareTo(BigDecimal.ZERO) == 0) { // Order pasar
                        order.setType(ContractOrderType.MARKET_PRICE);
                    }else{
                        order.setType(ContractOrderType.LIMIT_PRICE);
                    }
                    //Hitung dana jaminan yang harus dikurangi saat menutup posisi (jumlah yang ditutup / (jumlah yang dapat ditutup + jumlah yang dibekukan untuk penutupan) * total dana jaminan)
                    if (order.getDirection() == ContractOrderDirection.BUY) { // Beli untuk menutup posisi short
                        BigDecimal mPrinc = order.getVolume().divide(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition()), 8, RoundingMode.HALF_UP)
                                .multiply(wallet.getUsdtSellPrincipalAmount());
                        order.setPrincipalAmount(mPrinc);
                    } else {
                        BigDecimal mPrinc = order.getVolume().divide(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition()), 8, RoundingMode.HALF_UP).multiply(wallet.getUsdtBuyPrincipalAmount());
                        order.setPrincipalAmount(mPrinc);
                    }
                    contractOrderEntrustService.save(order);
                    try {
                        this.trade(order);
                        orderIterator.remove();
                    } catch (ParseException e) {
                        logger.info("Order bersyarat gagal, periksa mesin perdagangan");
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    /**
     * Sinkronkan informasi posisi
     */
    public void syncMemberPosition() {
        if (pooled) return;
        // Sinkronkan posisi pengguna terbaru
        synchronized (memberContractWalletList) {
            memberContractWalletList = memberContractWalletService.findAllNeedSync(contractCoin);
            logger.info(contractCoin.getSymbol() + "=====> Menyinkronkan data posisi terbaru pengguna, size: " + memberContractWalletList.size());
        }
    }

    /**
     * Periksa kondisi likuidasi
     */
    public void processBlastCheck(BigDecimal newPrice) {
        if (pooled) return;
        // Sinkronkan posisi pengguna terbaru
        synchronized (memberContractWalletList){
            Iterator<MemberContractWallet> walletIterator = memberContractWalletList.iterator();
            while(walletIterator.hasNext()) {
                MemberContractWallet wallet = walletIterator.next();
                if(wallet.getUsdtPattern() == ContractOrderPattern.FIXED) { // Dana jaminan terisolasi (isolated margin)
                    // Periksa apakah harga saat ini memicu likuidasi - perhitungan untuk posisi long
                    if(wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
//                        BigDecimal buyPL = newPrice.divide(wallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber());
                        BigDecimal buyPL = newPrice.subtract(wallet.getUsdtBuyPrice()).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber());
                        // Likuidasi terjadi jika rasio dana jaminan di bawah rasio minimum
                        if (buyPL.compareTo(BigDecimal.ZERO) < 0) {
                            // Hitung rasio dana jaminan
                            // (Hasil kontrak + jumlah dana jaminan - biaya penutupan posisi) / ((jumlah posisi tersedia + jumlah posisi dibekukan) * nilai nominal kontrak) < coin.maintenanceMarginRate
                            BigDecimal minNeedPrinc = wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).divide(wallet.getUsdtBuyLeverage(), 8, BigDecimal.ROUND_DOWN);
                            BigDecimal closeFee =wallet.getUsdtBuyPrincipalAmount().multiply(contractCoin.getCloseFee());

                            // Rasio dana jaminan saat ini = (hasil kontrak + dana jaminan - biaya penutupan posisi) / dana jaminan minimum yang diperlukan untuk kontrak
                            BigDecimal curRate = buyPL.add(wallet.getUsdtBuyPrincipalAmount()).subtract(closeFee).divide(minNeedPrinc, 8, BigDecimal.ROUND_DOWN);
                            if (curRate.compareTo(contractCoin.getMaintenanceMarginRate()) <= 0) {
                                // Tangani likuidasi posisi long
                                blastBuy(wallet, newPrice);
                                // Perbarui dompet pengguna
                                MemberContractWallet queryWallet = memberContractWalletService.findOne(wallet.getId());
                                memberContractWalletList.set(memberContractWalletList.indexOf(wallet), queryWallet);
                            }
                        }
                    }

                    // Periksa apakah harga saat ini memicu likuidasi - perhitungan untuk posisi short
                    if(wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
//                        BigDecimal sellPL = BigDecimal.ONE.subtract(newPrice.divide(wallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_DOWN)).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber());
                        BigDecimal sellPL = wallet.getUsdtSellPrice().subtract(newPrice).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber());
                        // Likuidasi terjadi jika rasio dana jaminan di bawah rasio minimum
                        if (sellPL.compareTo(BigDecimal.ZERO) < 0) {
                            // Hitung rasio dana jaminan
                            // (Hasil kontrak + jumlah dana jaminan) / ((jumlah posisi tersedia + jumlah posisi dibekukan) * nilai nominal kontrak) < coin.maintenanceMarginRate
                            // Dana jaminan yang diperlukan = (jumlah posisi short tersedia + jumlah posisi short dibekukan) * nilai nominal kontrak / pengali leverage kontrak
                            BigDecimal minNeedPrinc = wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).divide(wallet.getUsdtSellLeverage(),8, BigDecimal.ROUND_DOWN);
                            BigDecimal closeFee = wallet.getUsdtSellPrincipalAmount().multiply(contractCoin.getCloseFee());
                            // Rasio dana jaminan saat ini = (hasil kontrak + dana jaminan - biaya penutupan posisi) / dana jaminan minimum yang diperlukan untuk kontrak
                            BigDecimal curRate = sellPL.add(wallet.getUsdtSellPrincipalAmount()).subtract(closeFee).divide(minNeedPrinc, 8, BigDecimal.ROUND_DOWN);
                            if (curRate.compareTo(contractCoin.getMaintenanceMarginRate()) <= 0) {
                                // Tangani likuidasi posisi short
                                blastSell(wallet, newPrice);
                                // Perbarui dompet pengguna
                                MemberContractWallet queryWallet = memberContractWalletService.findOne(wallet.getId());
                                memberContractWalletList.set(memberContractWalletList.indexOf(wallet), queryWallet);
                            }
                        }
                    }
                }else{ // Dana jaminan silang (cross margin)
                    // Periksa apakah harga saat ini memicu likuidasi
                    // Hitung hasil posisi long
                    BigDecimal buyPL = BigDecimal.ZERO;
                    if(wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0){
                        buyPL = newPrice.subtract(wallet.getUsdtBuyPrice()).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber());
                    }
                    // Hitung hasil posisi short
                    BigDecimal sellPL = BigDecimal.ZERO;
                    if(wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0){
                        sellPL = wallet.getUsdtSellPrice().subtract(newPrice).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber());
                    }
                    // Total hasil posisi long dan short
                    // Likuidasi terjadi jika total hasil posisi long dan short negatif, dan dana jaminan posisi long + dana jaminan posisi short + saldo USDT tidak cukup untuk menutup kerugian
                    if(buyPL.add(sellPL).compareTo(BigDecimal.ZERO) < 0) {

                        BigDecimal buyPositionValue = wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).divide(wallet.getUsdtBuyLeverage(), 8, BigDecimal.ROUND_DOWN);
                        BigDecimal sellPositionValue = wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).divide(wallet.getUsdtSellLeverage(),8, BigDecimal.ROUND_DOWN);


                        BigDecimal buyCloseFee = wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).multiply(contractCoin.getCloseFee());
                        BigDecimal sellCloseFee = wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition()).multiply(wallet.getUsdtShareNumber()).multiply(newPrice).multiply(contractCoin.getCloseFee());

                        // Rasio dana jaminan silang: (hasil posisi long + hasil posisi short + dana jaminan posisi long + dana jaminan posisi short + saldo USDT tersedia di akun + jumlah USDT yang dibekukan di akun - biaya penutupan posisi long - biaya penutupan posisi short) / (dana jaminan minimum posisi long + dana jaminan minimum posisi short)
                        BigDecimal curRate = buyPL.add(sellPL).add(wallet.getUsdtBuyPrincipalAmount()).add(wallet.getUsdtSellPrincipalAmount()).add(wallet.getUsdtBalance()).add(wallet.getUsdtFrozenBalance()).subtract(buyCloseFee).subtract(sellCloseFee).divide(buyPositionValue.add(sellPositionValue), 8, BigDecimal.ROUND_DOWN);
                        //logger.info("Pemeriksaan likuidasi - Rasio dana jaminan: "+curRate + ", rasio dana jaminan pemeliharaan: " + contractCoin.getMaintenanceMarginRate());
                        if(curRate.compareTo(contractCoin.getMaintenanceMarginRate()) <= 0) {
                            logger.info("Pemeriksaan likuidasi, rasio margin: "+curRate);
                            // Likuidasi posisi long dan short
                            blastAll(wallet, newPrice);
                            // Perbarui dompet
                            MemberContractWallet queryWallet = memberContractWalletService.findOne(wallet.getId());
                            memberContractWalletList.set(memberContractWalletList.indexOf(wallet), queryWallet);
                        }
                    }
                }
            }
        }
    }

    // Likuidasi posisi long
    public void blastBuy(MemberContractWallet wallet, BigDecimal price) {
        if (pooled) return;
        logger.info("Likuidasi posisi long, ID pengguna: {}, harga eksekusi: {}", wallet.getMemberId(), price);
        // Hitung hasil posisi
//        BigDecimal buyPL = price.divide(wallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber());
        BigDecimal buyPL = price.subtract(wallet.getUsdtBuyPrice()).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber());

        BigDecimal closeFee = wallet.getUsdtBuyPrincipalAmount().multiply(contractCoin.getCloseFee());
        // Buat order kontrak baru
        ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
        orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
        orderEntrust.setMemberId(wallet.getMemberId()); // ID pengguna
        orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
        orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
        orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
        orderEntrust.setDirection(ContractOrderDirection.SELL); // Arah penutupan posisi: tutup short/tutup long
        orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        orderEntrust.setVolume(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())); // Jumlah kontrak untuk menutup posisi
        orderEntrust.setTradedVolume(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())); // Kuantitas yang sudah diperdagangkan
        orderEntrust.setTradedPrice(price); // Harga eksekusi
        orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
        orderEntrust.setPrincipalAmount(BigDecimal.ZERO); // Jumlah dana jaminan
        orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
        orderEntrust.setType(ContractOrderType.MARKET_PRICE);
        orderEntrust.setTriggerPrice(BigDecimal.ZERO); // Harga pemicu
        orderEntrust.setEntrustPrice(BigDecimal.ZERO); // Harga order
        orderEntrust.setEntrustType(ContractOrderEntrustType.CLOSE); // Tutup posisi
        orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
        orderEntrust.setShareNumber(wallet.getUsdtShareNumber());
        orderEntrust.setProfitAndLoss(buyPL); // Laba/rugi (dihitung hanya saat posisi ditutup)
        orderEntrust.setPatterns(wallet.getUsdtPattern()); // Mode posisi
        orderEntrust.setCloseFee(closeFee);
        orderEntrust.setCurrentPrice(price);
        orderEntrust.setIsBlast(1); // Ini adalah order likuidasi
        orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_SUCCESS); // Status order: aktif
        ContractOrderEntrust retObj = contractOrderEntrustService.save(orderEntrust);
        if(retObj != null) {
            logger.info("Mengosongkan posisi long");
            // Perbarui hasil platform
            contractCoinService.increaseTotalProfit(contractCoin.getId(), wallet.getUsdtBuyPrincipalAmount());

            // Tangani laba rugi pengguna secara terpusat
            handlePl(wallet.getMemberId(), BigDecimal.ZERO.subtract(wallet.getUsdtBuyPrincipalAmount()));

            // Perbarui biaya penutupan posisi yang diterima platform
            contractCoinService.increaseTotalCloseFee(contractCoin.getId(), closeFee);
            // Tangani biaya perdagangan secara terpusat
            handleFee(wallet.getMemberId(), closeFee);
            // Nolkan posisi long (jumlah tersedia + jumlah dibekukan) dan dana jaminannya
            memberContractWalletService.blastBuy(wallet.getId());
            wallet.setUsdtBuyPosition(BigDecimal.ZERO);
            wallet.setUsdtFrozenBuyPosition(BigDecimal.ZERO);
            wallet.setUsdtBuyPrincipalAmount(BigDecimal.ZERO);
            // Batalkan semua order jual untuk menutup posisi long (termasuk order bersyarat)
            List<ContractOrderEntrust> closingList = contractOrderEntrustService.queryAllEntrustClosingOrdersByContractCoin(wallet.getMemberId(), contractCoin.getId(), ContractOrderDirection.SELL);
            for(ContractOrderEntrust item : closingList) {
                cancelContractOrderEntrust(item, true);
            }
        }
    }

    // Likuidasi posisi short
    public void blastSell(MemberContractWallet wallet, BigDecimal price) {
        if (pooled) return;
        logger.info("Likuidasi posisi short, ID pengguna: {}, harga eksekusi: {}", wallet.getMemberId(), price);
        BigDecimal sellPL = wallet.getUsdtSellPrice().subtract(price).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber());
        BigDecimal closeFee = wallet.getUsdtSellPrincipalAmount().multiply(contractCoin.getCloseFee());
        // Buat order kontrak baru
        ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
        orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
        orderEntrust.setMemberId(wallet.getMemberId()); // ID pengguna
        orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
        orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
        orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
        orderEntrust.setDirection(ContractOrderDirection.BUY); // Arah penutupan posisi: tutup short/tutup long
        orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        orderEntrust.setVolume(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenSellPosition())); // Jumlah kontrak untuk menutup posisi
        orderEntrust.setTradedVolume(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())); // Kuantitas yang sudah diperdagangkan
        orderEntrust.setTradedPrice(price); // Harga eksekusi
        orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
        orderEntrust.setPrincipalAmount(BigDecimal.ZERO); // Jumlah dana jaminan
        orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
        orderEntrust.setType(ContractOrderType.MARKET_PRICE);
        orderEntrust.setTriggerPrice(BigDecimal.ZERO); // Harga pemicu
        orderEntrust.setEntrustPrice(BigDecimal.ZERO); // Harga order
        orderEntrust.setEntrustType(ContractOrderEntrustType.CLOSE); // Tutup posisi
        orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
        orderEntrust.setShareNumber(wallet.getUsdtShareNumber());
        orderEntrust.setProfitAndLoss(sellPL); // Laba rugi (dana jaminan - biaya penutupan posisi)
        orderEntrust.setPatterns(wallet.getUsdtPattern()); // Mode posisi
        orderEntrust.setCloseFee(closeFee);
        orderEntrust.setCurrentPrice(price);
        orderEntrust.setIsBlast(1); // Ini adalah order likuidasi
        orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_SUCCESS); // Status order: pengajuan berhasil
        ContractOrderEntrust retObj = contractOrderEntrustService.save(orderEntrust);
        if(retObj != null) {
            logger.info("Mengosongkan posisi short");
            // Perbarui hasil platform
            contractCoinService.increaseTotalProfit(contractCoin.getId(), wallet.getUsdtSellPrincipalAmount());
            // Tangani laba rugi pengguna secara terpusat
            handlePl(wallet.getMemberId(), BigDecimal.ZERO.subtract(wallet.getUsdtSellPrincipalAmount()));
            // Perbarui biaya penutupan posisi yang diterima platform
            contractCoinService.increaseTotalCloseFee(contractCoin.getId(), closeFee);
            // Tangani biaya perdagangan secara terpusat
            handleFee(wallet.getMemberId(), closeFee);

            // Nolkan posisi short (jumlah tersedia + jumlah dibekukan) dan dana jaminannya
            memberContractWalletService.blastSell(wallet.getId());

            // Perbarui dompet
            wallet.setUsdtSellPosition(BigDecimal.ZERO);
            wallet.setUsdtFrozenSellPosition(BigDecimal.ZERO);
            wallet.setUsdtSellPrincipalAmount(BigDecimal.ZERO);

            // Cari semua order penutupan posisi short
            // Batalkan semua order jual untuk menutup posisi long (termasuk order bersyarat)
            List<ContractOrderEntrust> closingList = contractOrderEntrustService.queryAllEntrustClosingOrdersByContractCoin(wallet.getMemberId(), contractCoin.getId(), ContractOrderDirection.BUY);
            for(ContractOrderEntrust item : closingList) {
                cancelContractOrderEntrust(item, true);
            }
        }
    }

    // Likuidasi posisi dengan dana jaminan silang
    public void blastAll(MemberContractWallet wallet, BigDecimal price) {
        if (pooled) return;
        logger.info("Likuidasi margin silang, ID pengguna: {}, harga eksekusi: {}", wallet.getMemberId(), price);

        // Tutup posisi long
        blastBuy(wallet, price);

        // Tutup posisi short
        blastSell(wallet, price);

        // Nolkan saldo tersedia
        memberContractWalletService.decreaseUsdtBalance(wallet.getId(), wallet.getUsdtBalance());

        // Perbarui hasil platform
        contractCoinService.increaseTotalProfit(contractCoin.getId(), wallet.getUsdtBalance());

        // Tangani laba rugi pengguna secara terpusat (seluruh dana habis karena kerugian)
        handlePl(wallet.getMemberId(), BigDecimal.ZERO.subtract(wallet.getUsdtBalance()));
    }

    // Batalkan order (order pengajuan)
    public synchronized void cancelContractOrderEntrust(ContractOrderEntrust orderEntrust, boolean isBlast) {
        if (pooled) return;
        // Cari order
        LinkedList<ContractOrderEntrust> list = null;
        if(orderEntrust.getEntrustType() == ContractOrderEntrustType.OPEN) {
            if(orderEntrust.getType() == ContractOrderType.SPOT_LIMIT) {
                list = this.openOrderSpotList;
                logger.info("Membatalkan order pembukaan posisi bersyarat");
            }else{
                logger.info("Membatalkan order pembukaan posisi tanpa syarat pemicu");
                list = this.openOrderList;
            }
        }else{
            if(orderEntrust.getType() == ContractOrderType.SPOT_LIMIT) {
                list = this.closeOrderSpotList;
                logger.info("Membatalkan order penutupan posisi bersyarat");
            }else{
                list = this.closeOrderList;
                logger.info("Membatalkan order penutupan posisi tanpa syarat pemicu");
            }
        }
        synchronized (list) {
            logger.info("Jumlah order dalam daftar pembatalan: {}", list.size());
            Iterator<ContractOrderEntrust> orderIterator = list.iterator();
            while ((orderIterator.hasNext())) {
                ContractOrderEntrust order = orderIterator.next();
                logger.info("ID order yang akan dibatalkan: {}, ID order pembukaan posisi: {}", orderEntrust.getId(), order.getId());
                if (order.getId().longValue() == orderEntrust.getId().longValue()) {
                    logger.info("Order ditemukan di mesin perdagangan, pembatalan diproses");
                    MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(orderEntrust.getMemberId(), contractCoin);
                    // Perbarui basis data
                    if(orderEntrust.getEntrustType() == ContractOrderEntrustType.OPEN) {
                        // Saat order pembukaan posisi dibatalkan, lepaskan USDT yang dibekukan
                        if(orderEntrust.getType() == ContractOrderType.LIMIT_PRICE || orderEntrust.getType() == ContractOrderType.MARKET_PRICE) {
                            // Untuk order limit atau order pasar, lepaskan dana jaminan yang dibekukan | Untuk order likuidasi, dana jaminan tidak perlu dilepaskan
                            if(!isBlast) {
                                memberContractWalletService.thawUsdtBalance(wallet, orderEntrust.getPrincipalAmount().add(orderEntrust.getOpenFee()));
                            }
                        }else{
                            // Tidak perlu tindakan untuk order bersyarat karena tidak ada aset yang dibekukan
                        }
                    }else{
                        if(orderEntrust.getType() == ContractOrderType.LIMIT_PRICE || orderEntrust.getType() == ContractOrderType.MARKET_PRICE) {
                            // Saat order penutupan posisi dibatalkan, lepaskan posisi (Position) yang dibekukan
                            if (orderEntrust.getDirection() == ContractOrderDirection.BUY) { // Order penutupan posisi - beli untuk menutup posisi short: lepaskan posisi short yang dibekukan
                                if(!isBlast) {
                                    memberContractWalletService.thrawUsdtSellPosition(wallet.getId(), orderEntrust.getVolume());
                                }
                            } else {
                                if(!isBlast) {
                                    memberContractWalletService.thrawUsdtBuyPosition(wallet.getId(), orderEntrust.getVolume());
                                }
                            }
                        }else{
                            // Tidak perlu tindakan untuk order bersyarat karena tidak ada aset yang dibekukan
                        }
                    }
                    contractOrderEntrustService.updateStatus(orderEntrust.getId(), ContractOrderEntrustStatus.ENTRUST_CANCEL);
                    orderIterator.remove();
                }
            }
        }
    }

    /**
     * Inisialisasi Thumb
     */
    public void initializeThumb() {
        this.thumb = new CoinThumb();
        this.thumb.setChg(BigDecimal.ZERO);                 // Persentase perubahan (contoh: 4%)
        this.thumb.setChange(BigDecimal.ZERO);              // Nilai perubahan
        this.thumb.setOpen(BigDecimal.ZERO);                // Harga pembukaan
        this.thumb.setClose(BigDecimal.ZERO);               // Harga penutupan
        this.thumb.setHigh(BigDecimal.ZERO);                // Harga tertinggi
        this.thumb.setLow(BigDecimal.ZERO);                 // Harga terendah
        this.thumb.setBaseUsdRate(BigDecimal.valueOf(7.0)); // Kurs USDT untuk aset dasar
        this.thumb.setLastDayClose(BigDecimal.ZERO);        // Harga penutupan hari sebelumnya
        this.thumb.setSymbol(this.symbol);                  // Simbol pasangan perdagangan
        this.thumb.setUsdRate(BigDecimal.valueOf(7.0));     // Kurs USDT
        this.thumb.setZone(0);                              // Zona perdagangan
        this.thumb.setVolume(BigDecimal.ZERO);              // Volume eksekusi
        this.thumb.setTurnover(BigDecimal.ZERO);            // Nilai transaksi
    }

    public void handleCoinThumb() {
        for (MarketHandler storage : handlers) {
            storage.handleTrade(symbol, getThumb());
        }
    }

    public void handleKLineStorage(KLine kLine) {
        for (MarketHandler storage : handlers) {
            storage.handleKLine(symbol, kLine);
        }
    }
    // Ambil simbol pasangan perdagangan
    public String getSymbol() { return this.symbol; }
    // Ambil simbol aset
    public String getCoinSymbol() { return this.coinSymbol; }
    // Ambil simbol aset dasar
    public String getBaseSymbol() { return this.baseSymbol; }
    // Ambil kuotasi harga terbaru untuk pasangan perdagangan
    public BigDecimal getNowPrice() { return this.nowPrice; }
    // Ambil data pasar terbaru untuk pasangan perdagangan
    public CoinThumb getThumb() {
        synchronized (priceLock) {
            this.thumb.setMarkPrice(nowPrice.signum() > 0 ? nowPrice : null);
            this.thumb.setMarkTime(lastUpdateTime > 0 ? lastUpdateTime : null);
        }
        return this.thumb;
    }
    // Ambil detail transaksi terbaru
    public List<ContractTrade> getLastedTradeList() { return this.lastedTradeList; }
    // Ambil data order book
    public TradePlate getTradePlate(ContractOrderDirection direction){
        if(direction == ContractOrderDirection.BUY){
            return buyTradePlate;
        }
        else{
            return sellTradePlate;
        }
    }
    // Atur layanan aset kontrak
    public void setContractCoinService(ContractCoinService contractCoinService) { this.contractCoinService = contractCoinService; }
    // Atur layanan order kontrak
    public void setContractOrderEntrustService(ContractOrderEntrustService contractOrderEntrustService){ this.contractOrderEntrustService = contractOrderEntrustService; }
    // Tambahkan handler
    public void addHandler(MarketHandler storage) {
        handlers.add(storage);
    }
    public void setExchangePushJob(ExchangePushJob job) { this.exchangePushJob = job; }

    public void setMemberTransactionService(MemberTransactionService memberTransactionService) {
        this.memberTransactionService = memberTransactionService;
    }

    public void setMemberContractWalletService(MemberContractWalletService memberContractWalletService) {
        this.memberContractWalletService = memberContractWalletService;
    }

    public void setSwapFundsService(SwapFundsService swapFundsService) { this.swapFundsService = swapFundsService; }

    public void setMemberWalletService(MemberWalletService memberWalletService) { this.memberWalletService = memberWalletService; }

    public void setSharedUsdtFuturesService(SharedUsdtFuturesService service) { this.sharedUsdtFuturesService = service; }

    public boolean usesSharedUsdt() { return pooled; }

    /**
     * Perbarui informasi pasangan perdagangan kontrak
     * @param coin
     */
    public void updateContractCoin(ContractCoin coin) {
        if (coin != null && contractCoin != null && symbol.equals(coin.getSymbol())
                && contractCoin.getId().equals(coin.getId())) contractCoin = coin;
    }


    /**
     * Likuidasi pada titik tertentu
     * @param newPrice
     */
    public void refreshBlastPrice(BigDecimal newPrice) {
        if (!this.isStarted || pooled) return;
        logger.info("========>>>>>> Likuidasi pada harga yang ditentukan: {}", newPrice);

        this.process(newPrice);
    }

    /**
     * Ambil informasi posisi seluruh pengguna dari mesin pencocokan
     * @return
     */
    public List<MemberContractWallet> getMemberContractWalletList() {
        return this.memberContractWalletList;
    }

    /**
     * Tangani biaya perdagangan
     */
    public void handleFee(Long memberId, BigDecimal fee){
        logger.info("Memproses biaya transaksi, pengguna: {}, biaya: {}", memberId, fee);
    }

    /**
     * Tangani laba rugi
     */
    public void handlePl(Long memberId, BigDecimal pL){
        if (pooled) return;
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setFee(BigDecimal.ZERO);
        memberTransaction.setAmount(pL);
        memberTransaction.setMemberId(memberId);
        memberTransaction.setSymbol(contractCoin.getSymbol().split("/")[1]);
        memberTransaction.setType(pL.compareTo(BigDecimal.ZERO) > 0 ? TransactionType.CONTRACT_PROFIT : TransactionType.CONTRACT_LOSS);
        memberTransaction.setCreateTime(DateUtil.getCurrentDate());
        memberTransaction.setRealFee("0");
        memberTransaction.setDiscountFee("0");
        memberTransaction = memberTransactionService.save(memberTransaction);

        logger.info("Memproses laba/rugi, pengguna: {}, laba/rugi aktual: {}", memberId, pL);
    }

    /**
     * Perbarui dompet
     * @param walletId
     */
    public void memberWalletChange(Long walletId) {
        if (pooled || contractCoin == null || walletId == null) return;
        synchronized (memberContractWalletList) {
            MemberContractWallet wallet = memberContractWalletService.findOne(walletId);
            memberContractWalletList.removeIf(row -> walletId.equals(row.getId()));
            if (wallet != null && wallet.getContractCoin() != null && contractCoin.getId().equals(wallet.getContractCoin().getId())) {
                memberContractWalletList.add(wallet);
            }
        }
    }
}

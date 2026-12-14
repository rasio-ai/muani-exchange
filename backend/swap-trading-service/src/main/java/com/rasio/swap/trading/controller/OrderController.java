package com.rasio.swap.trading.controller;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.service.CoinService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.MessageResult;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.core.entity.ContractOrderEntrustStatus;
import com.rasio.swap.core.entity.ContractOrderEntrustType;
import com.rasio.swap.core.entity.ContractOrderPattern;
import com.rasio.swap.core.entity.ContractOrderType;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import com.rasio.swap.core.service.MemberContractWalletService;
import com.rasio.swap.core.util.GeneratorUtil;
import com.rasio.swap.trading.service.SharedUsdtFuturesService;
import com.rasio.swap.trading.service.SwapFundsService;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.swap.trading.consumer.MemberConsumer;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.trading.engine.Tpsl;
import com.rasio.swap.trading.engine.TradingHours;

import com.rasio.shared.entity.transform.AuthMember;


import lombok.extern.slf4j.Slf4j;
import org.apache.shiro.util.Assert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.List;

/**
 * Kelas pemroses order
 */
@Slf4j
@RestController
@RequestMapping("/order")
public class OrderController {
    @Autowired
    private MemberWalletService walletService;

    @Autowired
    private CoinService coinService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${exchange.max-cancel-times:-1}")
    private int maxCancelTimes;

    @Autowired
    private LocaleMessageSourceService msService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private ContractCoinService contractCoinService;

    @Autowired
    private ContractOrderEntrustService contractOrderEntrustService;

    @Autowired
    private MemberTransactionService memberTransactionService;

    @Autowired
    private MemberContractWalletService memberContractWalletService;

    @Autowired
    private SwapFundsService swapFundsService;

    @Autowired
    private SharedUsdtFuturesService sharedUsdtFuturesService;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory; // Factory mesin kontrak

    private SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    /** tradfi1: answer code of a refused order because the contract's price is older than tm.feed.stale-ms. */
    public static final int PRICE_STALE_CODE = 5030;

    /**
     * Stale-price guard (tradfi1). Null when the engine price is fresh. Applied before anything is written, to every open
     * and to market/limit closes: those fill at the engine price at once (a crossing limit close too). Plan closes
     * trigger only on a fresh tick, and cancels never look at the price, so both stay allowed.
     */
    MessageResult staleGuard(String symbol) {
        ContractCoinMatch match = contractCoinMatchFactory.getContractCoinMatch(symbol);
        if (match == null) return MessageResult.error(500, msService.getMessage("CONTRACT_ENGINE_ERROR"));
        if (!match.isPriceStale()) return null;
        log.warn("order refused, price feed stale: {}", symbol);
        return MessageResult.error(PRICE_STALE_CODE, msService.getMessage("PRICE_STALE"));
    }

    /** swaphours B: answer code of an open refused because the contract is outside its trading hours. */
    public static final int MARKET_CLOSED_CODE = 5031;

    java.util.function.LongSupplier clock = System::currentTimeMillis; // tests swap it

    /**
     * swaphours B: close-only outside the contract's trading hours (contract_coin.trading_hours, read from the DB row of
     * this request). Null when open or when there is no schedule (crypto). Only opens call it: closes, close-all,
     * TP/SL edits and cancels stay allowed while closed.
     */
    MessageResult marketClosedGuard(ContractCoin coin) {
        TradingHours h = TradingHours.of(coin.getTradingHours());
        java.time.Instant now = java.time.Instant.ofEpochMilli(clock.getAsLong());
        if (h == null || h.isOpen(now)) return null;
        String opens = TradingHours.label(h.nextOpen(now));
        log.info("open refused, market closed: {} opens {}", coin.getSymbol(), opens);
        return MessageResult.error(MARKET_CLOSED_CODE, msService.getMessage("MARKET_CLOSED", new Object[]{opens}));
    }

    /**
     * f5c TP / SL check against the entry (or expected fill) price {@code entry}; {@code wallet} is the position as it
     * will be (the SL must not sit where the engine would already liquidate it); {@code now} > 0 also refuses a level the
     * market has already crossed (it would act as a market close). Null = valid; 0 / null levels = none.
     */
    MessageResult tpslError(boolean isLong, BigDecimal entry, BigDecimal tp, BigDecimal sl, MemberContractWallet wallet, ContractCoin coin, BigDecimal now) {
        if ((tp != null && tp.signum() < 0) || (sl != null && sl.signum() < 0)) return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        String key = Tpsl.validate(isLong, entry, tp, sl);
        if (key == null && now != null && now.signum() > 0 && Tpsl.firedLevel(isLong, tp, sl, now) != null) key = "TPSL_CROSSED";
        if (key == null && sl != null && sl.signum() > 0 && Tpsl.liquidatedAt(wallet, coin, isLong, sl)) key = Tpsl.SL_LIQ;
        return key == null ? null : MessageResult.error(500, msService.getMessage(key));
    }

    static MessageResult pooledError(LocaleMessageSourceService messages, SwapFundsService.FundsException e) {
        String key = e.getMessage();
        return MessageResult.error("PRICE_STALE".equals(key) ? PRICE_STALE_CODE : 500, messages.getMessage(key));
    }

    /**
     * Ajukan order kontrak (buka posisi) - berjaminan USDT
     * Dua jenis operasi: beli untuk membuka posisi long, jual untuk membuka posisi long
     *
     * @param authMember
     * @return
     */
    @RequestMapping("open")
    public MessageResult openOrder(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                   @RequestParam(value = "contractCoinId") Long contractCoinId,// Pasangan perdagangan kontrak
                                   @RequestParam(value = "direction") ContractOrderDirection direction,// 1: beli (tutup posisi short), 2: jual (tutup posisi long)
                                   @RequestParam(value = "type") ContractOrderType type,// 0: pasar, 1: limit, 2: order bersyarat
                                   @RequestParam(value = "triggerPrice", required = false) BigDecimal triggerPrice,// Harga pemicu
                                   @RequestParam(value = "entrustPrice") BigDecimal entrustPrice,// Harga order (jika 0 pada order bersyarat, eksekusi pada harga pasar)
                                   @RequestParam(value = "leverage") BigDecimal leverage,// Harga order
                                   @RequestParam(value = "volume") BigDecimal volume,// Kuantitas order (dalam kontrak)
                                   @RequestParam(value = "tpPrice", required = false) BigDecimal tpPrice,// f5c: attached on fill
                                   @RequestParam(value = "slPrice", required = false) BigDecimal slPrice
    ) {

        // Validasi input
        if (contractCoinId == null || direction == null || type == null || leverage == null || volume == null) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        if (direction != ContractOrderDirection.BUY && direction != ContractOrderDirection.SELL) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        if (type != ContractOrderType.MARKET_PRICE && type != ContractOrderType.LIMIT_PRICE && type != ContractOrderType.SPOT_LIMIT) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }

        // Periksa apakah pasangan perdagangan ada
        ContractCoin contractCoin = contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("NONSUPPORT_COIN"));
        }
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            return placePooled(authMember.getId(), contractCoin, ContractOrderEntrustType.OPEN, direction, type,
                    triggerPrice, entrustPrice, volume, leverage, tpPrice, slPrice);
        }
        MessageResult closed = marketClosedGuard(contractCoin);
        if (closed != null) return closed;
        MessageResult stale = staleGuard(contractCoin.getSymbol());
        if (stale != null) return stale;
        // Periksa apakah dompet pengguna ada
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (memberContractWallet == null) {
            // option 3a: an open pulls USDT from spot, so a member without this pair's row gets one (registration logic)
            try {
                memberContractWalletService.save(MemberConsumer.newWallet(authMember.getId(), contractCoin));
            } catch (DataIntegrityViolationException e) {
                // a concurrent open created it first (UNIQUE member_id, contract_id)
            }
            memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
            if (memberContractWallet == null) {
                return MessageResult.error(500, msService.getMessage("WALLET_NOT_IN"));
            }
        }
        // Coba ubah kontrak (hanya dapat diubah jika tidak ada posisi terbuka)
        BigDecimal walletPosition = direction == ContractOrderDirection.BUY ? memberContractWallet.getUsdtBuyPosition().add(memberContractWallet.getUsdtFrozenBuyPosition()) : memberContractWallet.getUsdtSellPosition().add(memberContractWallet.getUsdtFrozenSellPosition());
        // Jika tidak ada posisi terbuka, sekalian ubah kontrak saat mengajukan order
        if(walletPosition.compareTo(BigDecimal.ZERO) == 0) {
            if(direction == ContractOrderDirection.BUY) {
                memberContractWalletService.modifyUsdtBuyLeverage(memberContractWallet.getId(), leverage);
            }else{
                memberContractWalletService.modifyUsdtSellLeverage(memberContractWallet.getId(), leverage);
            }
        }
        ContractOrderPattern pattern = memberContractWallet.getUsdtPattern();
        // Ambil leverage kontrak
        leverage = direction == ContractOrderDirection.BUY ? memberContractWallet.getUsdtBuyLeverage() : memberContractWallet.getUsdtSellLeverage();
        // Harga order wajib diisi untuk order limit dan order bersyarat
        if (type == ContractOrderType.LIMIT_PRICE || type == ContractOrderType.SPOT_LIMIT) {
            if (entrustPrice == null) {
                return MessageResult.error(500, msService.getMessage("INPUT_COMMISSION_PRICE"));
            }
        }
        // Validasi pengguna
        Member member = memberService.findOne(authMember.getId());
        if (member == null) return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        // Periksa apakah pengguna dilarang berdagang
        if (member.getTransactionStatus().equals(BooleanEnum.IS_FALSE)) {
            return MessageResult.error(500, msService.getMessage("CANNOT_TRADE"));
        }

        // Periksa apakah pasangan perdagangan dapat digunakan
        if (contractCoin.getEnable() != 1 || contractCoin.getExchangeable() != 1) {
            return MessageResult.error(500, msService.getMessage("COIN_FORBIDDEN"));
        }
        // Apakah pembukaan posisi long diizinkan (mengantisipasi kenaikan harga)?
        if (contractCoin.getEnableOpenBuy() == BooleanEnum.IS_FALSE && direction == ContractOrderDirection.BUY) {
            return MessageResult.error(500, msService.getMessage("SUSPEND_LONG1"));
        }
        // Apakah pembukaan posisi short diizinkan (mengantisipasi penurunan harga)?
        if (contractCoin.getEnableOpenSell() == BooleanEnum.IS_FALSE && direction == ContractOrderDirection.SELL) {
            return MessageResult.error(500, msService.getMessage("SUSPEND_SHORT1"));
        }
        // Apakah pembukaan posisi long dengan order pasar diizinkan?
        if (contractCoin.getEnableMarketBuy() == BooleanEnum.IS_FALSE && direction == ContractOrderDirection.BUY) {
            return MessageResult.error(500, msService.getMessage("SUSPEND_LONG2"));
        }
        // Apakah pembukaan posisi short dengan order pasar diizinkan?
        if (contractCoin.getEnableMarketSell() == BooleanEnum.IS_FALSE && direction == ContractOrderDirection.SELL) {
            return MessageResult.error(500, msService.getMessage("SUSPEND_SHORT2"));
        }

        // Periksa apakah leverage kontrak berada dalam rentang yang ditetapkan
        if (contractCoin.getLeverageType() == 1) { // Leverage diskret
            String[] leverageArr = contractCoin.getLeverage().split(",");
            boolean isExist = false;
            for (String str : leverageArr) {
                if (BigDecimal.valueOf(Integer.parseInt(str)).compareTo(leverage) == 0) {
                    isExist = true;
                }
            }
            if (!isExist) {
                return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_NOT_EXIST"));
            }
        } else { // Leverage dalam rentang
            String[] leverageArr = contractCoin.getLeverage().split(",");
            if (leverageArr.length != 2) return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_ERROR"));

            BigDecimal low = BigDecimal.valueOf(Integer.parseInt(leverageArr[0]));
            BigDecimal high = BigDecimal.valueOf(Integer.parseInt(leverageArr[1]));
            if (leverage.compareTo(low) < 0 || leverage.compareTo(high) > 0) {
                return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_NOT_ALLOWED"));
            }
        }
        // Periksa apakah kuantitas order berada dalam rentang yang diizinkan
        if (volume.compareTo(contractCoin.getMinShare()) < 0)
            return MessageResult.error(500, msService.getMessage("NO_LESS_THAN") + contractCoin.getMinShare() + msService.getMessage("LOT"));
        if (volume.compareTo(contractCoin.getMaxShare()) > 0)
            return MessageResult.error(500, msService.getMessage("NO_HIGHER_THAN") + contractCoin.getMaxShare() + msService.getMessage("LOT"));
        if(volume.compareTo(BigDecimal.ONE) < 0)
            return MessageResult.error(500, msService.getMessage("INCORRECT_OPENING_NUMBER"));//Kurang dari 1 kontrak
        if(BigDecimal.valueOf(volume.intValue()).compareTo(volume) != 0)
            return MessageResult.error(500, msService.getMessage("INCORRECT_OPENING_NUMBER")); // Mengandung pecahan desimal

        // Periksa apakah mesin kontrak ada
        if (!contractCoinMatchFactory.containsContractCoinMatch(contractCoin.getSymbol())) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ENGINE_ERROR"));
        }

        // Hitung harga pembukaan (slippage > untuk order pasar)
        BigDecimal openPrice = BigDecimal.ZERO;
        BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(contractCoin.getSymbol()).getNowPrice();
        // Periksa apakah harga order terlalu tinggi atau rendah (order limit harus diajukan dalam rentang harga 2%)
        if(type == ContractOrderType.LIMIT_PRICE) {
            if(entrustPrice.compareTo(currentPrice.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(0.2)))) > 0
                    || entrustPrice.compareTo(currentPrice.multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(0.2)))) < 0) {
                return MessageResult.error(500, msService.getMessage("ORDER_PRICE_OVERRUN"));
            }
        }

        // Perkirakan harga eksekusi order pasar
        openPrice = currentPrice;
        if (direction == ContractOrderDirection.BUY) { // Beli untuk membuka posisi long: hitung slippage, lalu eksekusi pada harga yang lebih tinggi
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                openPrice = currentPrice.add(currentPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                openPrice = currentPrice.add(contractCoin.getSpread());
            }
        } else { // Jual untuk membuka posisi short: hitung slippage, lalu eksekusi pada harga yang lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                openPrice = currentPrice.subtract(currentPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                openPrice = currentPrice.subtract(contractCoin.getSpread());
            }
        }
        if (openPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ENGINE_ERROR"));
        }

        // Sebelum membuka posisi, periksa kecukupan dana jaminan
        /**
         * Bagian kode ini menghitung dana jaminan kontrak
         * Saat membuka posisi, hitung dana jaminan untuk semua order posisi terbuka dan order aktif, tidak terbatas pada aset ini
         *
         */
        // 0. Hitung dana jaminan yang diperlukan untuk order pembukaan posisi ini
        // Jumlah kontrak * nilai nominal kontrak / leverage kontrak (rumus ini berlaku untuk kontrak berjaminan USDT, yaitu mode yang menggunakan USDT sebagai dana jaminan)
        BigDecimal principalAmount = volume.multiply(contractCoin.getShareNumber()).multiply(currentPrice).divide(leverage, 4, BigDecimal.ROUND_DOWN);

        // 1. Hitung biaya pembukaan posisi (jumlah kontrak * nilai nominal kontrak * tarif biaya pembukaan posisi)
        // 1. Hitung biaya pembukaan posisi (dana jaminan * tarif biaya pembukaan posisi)
        BigDecimal openFee = principalAmount.multiply(contractCoin.getOpenFee());

        // Open check (FIXED: free balance; CROSSED: free balance minus a negative uPnL + long margin, unchanged math in
        // SwapFundsService.shortfall). Option 3a: a gap is pulled from spot USDT inside the open transaction below.
        // Plan (stop) orders freeze and pull nothing at placement; f5c: spot may cover them too (the engine pulls at the
        // trigger, ContractCoinMatch.processOpenSpotEntrustList), so they are no longer refused on an empty pair wallet.
        BigDecimal pull = SwapFundsService.shortfall(memberContractWallet, principalAmount.add(openFee), currentPrice);
        MemberWallet spotUsdt = null;
        if (pull.signum() > 0) {
            spotUsdt = walletService.findByCoinUnitAndMemberId("USDT", authMember.getId());
            if (spotUsdt == null || spotUsdt.getBalance().compareTo(pull) < 0) {
                return MessageResult.error(500, msService.getMessage("SWAP_BALANCE_NOT_ENOUGH"));
            }
        }
        if (type == ContractOrderType.SPOT_LIMIT) {
            pull = BigDecimal.ZERO;
            spotUsdt = null;
        }

        // Harga pemicu order bersyarat harus lebih besar dari 0
        if(type == ContractOrderType.SPOT_LIMIT) {
            if(triggerPrice == null || triggerPrice.compareTo(BigDecimal.ZERO) <= 0) {
                return MessageResult.error(500, msService.getMessage("TRIGGER_PRICE1"));
            }
            if(entrustPrice.compareTo(BigDecimal.ZERO) < 0) {
                return MessageResult.error(500, msService.getMessage("TRIGGER_PRICE2"));
            }
            // the engine fires a plan open once price crosses the trigger from where it was at placement; equal = no side
            if (triggerPrice.compareTo(currentPrice) == 0) {
                return MessageResult.error(500, msService.getMessage("TRIGGER_PRICE1"));
            }
        }

        // f5c: TP / SL at placement, checked against the expected fill and the position after it; attached on fill
        boolean isLong = direction == ContractOrderDirection.BUY;
        if ((tpPrice != null && tpPrice.signum() != 0) || (slPrice != null && slPrice.signum() != 0)) {
            BigDecimal entry = type == ContractOrderType.MARKET_PRICE ? openPrice
                    : type == ContractOrderType.LIMIT_PRICE ? entrustPrice
                    : entrustPrice.signum() > 0 ? entrustPrice : triggerPrice;
            MessageResult bad = tpslError(isLong, entry, tpPrice, slPrice,
                    Tpsl.afterOpen(memberContractWallet, contractCoin, isLong, volume, entry, principalAmount, openFee), contractCoin,
                    type == ContractOrderType.MARKET_PRICE ? currentPrice : null);
            if (bad != null) return bad;
        }
        // Buat order kontrak baru
        ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
        orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
        orderEntrust.setMemberId(member.getId()); // ID pengguna
        orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
        orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
        orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
        orderEntrust.setDirection(direction); // Arah pembukaan posisi: long/short
        orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        orderEntrust.setVolume(volume); // Jumlah kontrak untuk membuka posisi
        orderEntrust.setTradedVolume(BigDecimal.ZERO); // Kuantitas yang sudah diperdagangkan
        orderEntrust.setTradedPrice(BigDecimal.ZERO); // Harga eksekusi
        orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
        orderEntrust.setPrincipalAmount(principalAmount); // Jumlah dana jaminan
        orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
        orderEntrust.setType(type);
        orderEntrust.setTriggerPrice(triggerPrice); // Harga pemicu
        orderEntrust.setEntrustPrice(entrustPrice); // Harga order
        orderEntrust.setEntrustType(ContractOrderEntrustType.OPEN); // Buka posisi
        orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
        orderEntrust.setShareNumber(contractCoin.getShareNumber());
        orderEntrust.setProfitAndLoss(BigDecimal.ZERO); // Laba/rugi (dihitung hanya saat posisi ditutup)
        orderEntrust.setPatterns(memberContractWallet.getUsdtPattern()); // Mode posisi
        orderEntrust.setOpenFee(openFee); // Biaya pembukaan posisi
        orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_ING); // Status order: aktif
        orderEntrust.setCurrentPrice(currentPrice);
        orderEntrust.setIsBlast(0); // Bukan order likuidasi
        orderEntrust.setTpPrice(tpPrice != null && tpPrice.signum() > 0 ? tpPrice : null);
        orderEntrust.setSlPrice(slPrice != null && slPrice.signum() > 0 ? slPrice : null);
        if(type == ContractOrderType.SPOT_LIMIT) { // Apakah ini order bersyarat?
            orderEntrust.setIsFromSpot(1);
        }else{
            orderEntrust.setIsFromSpot(0);
        }

        // Bekukan dana jaminan + biaya (bekukan dana untuk order limit atau pasar, bukan untuk order bersyarat) dan simpan order dalam satu transaksi:
        // a freeze that hits 0 rows (concurrent open drained the wallet) saves nothing and never reaches matching
        BigDecimal freeze = type == ContractOrderType.SPOT_LIMIT ? BigDecimal.ZERO : principalAmount.add(openFee);
        ContractOrderEntrust retObj;
        try {
            retObj = swapFundsService.openOrder(orderEntrust, memberContractWallet.getId(), freeze,
                    spotUsdt == null ? null : spotUsdt.getId(), pull);
        } catch (SwapFundsService.FundsException e) {
            return MessageResult.error(500, msService.getMessage(e.getMessage()));
        }

        if (retObj != null) {
            // Kirim pesan ke sistem Exchange
            kafkaTemplate.send("swap-order-open", JSON.toJSONString(retObj));

            //Kirim notifikasi perubahan dompet
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("symbol", contractCoin.getSymbol());
            jsonObj.put("walletId", memberContractWallet.getId());
            kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));

            log.info(">>>>>>>>>> Order berhasil dikirim >>>>>>>>>>");
            // Kembalikan hasil
            MessageResult result = MessageResult.success(msService.getMessage("SWAP_SUCCESS"));
            result.setData(retObj);
            return result;
        } else {
            // Kembalikan hasil
            MessageResult result = MessageResult.error(msService.getMessage("SWAP_FAILED"));
            result.setData(null);
            return result;
        }
    }

    /**
     * Tutup posisi kontrak
     * Empat jenis operasi: beli untuk menutup posisi short, jual untuk menutup posisi long
     *
     * @param authMember
     * @return
     */
    @RequestMapping("close")
    public MessageResult closeOrder(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                    @RequestParam(value = "contractCoinId") Long contractCoinId,// Pasangan perdagangan kontrak
                                    @RequestParam(value = "direction") ContractOrderDirection direction,// 1: beli (tutup posisi short), 2: jual (tutup posisi long)
                                    @RequestParam(value = "type") ContractOrderType type,// 1: pasar, 2: limit, 3: order bersyarat
                                    @RequestParam(value = "triggerPrice", required = false) BigDecimal triggerPrice,// Harga pemicu
                                    @RequestParam(value = "entrustPrice") BigDecimal entrustPrice,// Harga order (jika 0 pada order bersyarat, eksekusi pada harga pasar)
                                    @RequestParam(value = "volume") BigDecimal volume// Kuantitas order (dalam kontrak)
    ) {
        // Validasi input
        if (contractCoinId == null || direction == null || type == null || volume == null) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        // Periksa apakah kontrak ada
        ContractCoin contractCoin = contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            return placePooled(authMember.getId(), contractCoin, ContractOrderEntrustType.CLOSE, direction, type,
                    triggerPrice, entrustPrice, volume, null, null, null);
        }
        if (type != ContractOrderType.SPOT_LIMIT) {
            MessageResult stale = staleGuard(contractCoin.getSymbol());
            if (stale != null) return stale;
        }
        // Harga order wajib diisi untuk order limit dan order bersyarat
        if (type == ContractOrderType.LIMIT_PRICE || type == ContractOrderType.SPOT_LIMIT) {
            if (entrustPrice == null) {
                return MessageResult.error(500, msService.getMessage("INPUT_COMMISSION_PRICE"));
            }
        }
        // Validasi pengguna
        Member member = memberService.findOne(authMember.getId());
        if (member == null) return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        // Periksa apakah pengguna dilarang berdagang
        if (member.getTransactionStatus().equals(BooleanEnum.IS_FALSE)) {
            return MessageResult.error(500, msService.getMessage("CANNOT_TRADE"));
        }

        // Ambil akun
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (memberContractWallet == null) {
            return MessageResult.error(500, msService.getMessage("NONSUPPORT_COIN"));
        }

        if(volume.compareTo(BigDecimal.ONE) < 0)
            return MessageResult.error(500, msService.getMessage("INCORRECT_NUMBER_CLOSING_POSITIONS"));//Kurang dari 1 kontrak
        if(BigDecimal.valueOf(volume.intValue()).compareTo(volume) != 0)
            return MessageResult.error(500, msService.getMessage("INCORRECT_NUMBER_CLOSING_POSITIONS")); // Mengandung pecahan desimal
        BigDecimal closeFee = BigDecimal.ZERO;
        if (direction == ContractOrderDirection.BUY) {
            closeFee = volume.multiply(contractCoin.getShareNumber()).multiply(memberContractWallet.getUsdtSellPrice()).divide(memberContractWallet.getUsdtSellLeverage(), 4, BigDecimal.ROUND_DOWN).multiply(contractCoin.getCloseFee());
            // Beli untuk menutup posisi short; periksa apakah ukuran posisi short mencukupi
            if (memberContractWallet.getUsdtSellPosition().compareTo(volume) < 0) {
                return MessageResult.error(500, msService.getMessage("WRONG_AMOUNT_COMMISSION"));
            }
        } else {
            closeFee = volume.multiply(contractCoin.getShareNumber()).multiply(memberContractWallet.getUsdtBuyPrice()).divide(memberContractWallet.getUsdtBuyLeverage(), 4, BigDecimal.ROUND_DOWN).multiply(contractCoin.getCloseFee());
            // Jual untuk menutup posisi long; periksa apakah ukuran posisi long mencukupi
            if (memberContractWallet.getUsdtBuyPosition().compareTo(volume) < 0) {
                return MessageResult.error(500, msService.getMessage("WRONG_AMOUNT_COMMISSION"));
            }
        }

        BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(contractCoin.getSymbol()).getNowPrice();

        // Periksa apakah harga order terlalu tinggi atau rendah (order limit harus diajukan dalam rentang harga 2%)
        if(type == ContractOrderType.LIMIT_PRICE) {
            if(entrustPrice.compareTo(currentPrice.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(0.02)))) > 0
                    || entrustPrice.compareTo(currentPrice.multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(0.02)))) < 0) {
                return MessageResult.error(500, msService.getMessage("ORDER_PRICE_OVERRUN"));
            }
        }

        // 1. Hitung biaya pembukaan posisi (jumlah kontrak * nilai nominal kontrak * tarif biaya pembukaan posisi)
        // 1. Hitung biaya penutupan posisi (dana jaminan * tarif biaya pembukaan posisi)



        // Buat order kontrak baru
        ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
        orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
        orderEntrust.setMemberId(member.getId()); // ID pengguna
        orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
        orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
        orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
        orderEntrust.setDirection(direction); // Arah penutupan posisi: tutup short/tutup long
        orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        orderEntrust.setVolume(volume); // Jumlah kontrak untuk menutup posisi
        orderEntrust.setTradedVolume(BigDecimal.ZERO); // Kuantitas yang sudah diperdagangkan
        orderEntrust.setTradedPrice(BigDecimal.ZERO); // Harga eksekusi
        orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
        orderEntrust.setPrincipalAmount(BigDecimal.ZERO); // Jumlah dana jaminan
        orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
        orderEntrust.setType(type);
        orderEntrust.setTriggerPrice(triggerPrice); // Harga pemicu
        orderEntrust.setEntrustPrice(entrustPrice); // Harga order
        orderEntrust.setEntrustType(ContractOrderEntrustType.CLOSE); // Buka posisi
        orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
        orderEntrust.setShareNumber(contractCoin.getShareNumber());
        orderEntrust.setProfitAndLoss(BigDecimal.ZERO); // Laba/rugi (dihitung hanya saat posisi ditutup)
        orderEntrust.setPatterns(memberContractWallet.getUsdtPattern()); // Mode posisi
        orderEntrust.setCloseFee(closeFee);
        orderEntrust.setCurrentPrice(currentPrice);
        orderEntrust.setIsBlast(0); // Bukan order likuidasi
        if(type == ContractOrderType.SPOT_LIMIT) { // Apakah ini order bersyarat?
            orderEntrust.setIsFromSpot(1);
        }else{
            orderEntrust.setIsFromSpot(0);
        }
        //Hitung dana jaminan yang harus dikurangi saat menutup posisi (jumlah yang ditutup / (jumlah yang dapat ditutup + jumlah yang dibekukan untuk penutupan) * total dana jaminan)
        if(type != ContractOrderType.SPOT_LIMIT) {
            if (direction == ContractOrderDirection.BUY) { // Beli untuk menutup posisi short
                BigDecimal mPrinc = volume.divide(memberContractWallet.getUsdtSellPosition().add(memberContractWallet.getUsdtFrozenSellPosition()), 8, RoundingMode.HALF_UP).multiply(memberContractWallet.getUsdtSellPrincipalAmount());
                orderEntrust.setPrincipalAmount(mPrinc);
            } else {
                BigDecimal mPrinc = volume.divide(memberContractWallet.getUsdtBuyPosition().add(memberContractWallet.getUsdtFrozenBuyPosition()), 8, RoundingMode.HALF_UP).multiply(memberContractWallet.getUsdtBuyPrincipalAmount());
                orderEntrust.setPrincipalAmount(mPrinc);
            }
        }

        // Hitung harga eksekusi setelah slippage (gunakan harga ini untuk order pasar)
        BigDecimal dealPrice = currentPrice;
        if (direction == ContractOrderDirection.BUY) { // Beli untuk menutup posisi short: hitung slippage, harga lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                dealPrice = currentPrice.add(currentPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                dealPrice = currentPrice.add(contractCoin.getSpread());
            }
        } else { // Jual untuk membuka posisi short: hitung slippage, lalu eksekusi pada harga yang lebih rendah
            if (contractCoin.getSpreadType() == 1) { // Jenis slippage: persentase
                dealPrice = currentPrice.subtract(currentPrice.multiply(contractCoin.getSpread())); // Eksekusi pada harga saat ini (atau harga setelah slippage)
            } else { // Jenis slippage: nominal tetap
                dealPrice = currentPrice.subtract(contractCoin.getSpread());
            }
        }
        //
        if (dealPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ENGINE_ERROR"));
        }

        // Bekukan posisi saat mengajukan order limit atau pasar; order bersyarat tidak memerlukan pembekuan
        if(type == ContractOrderType.LIMIT_PRICE || type == ContractOrderType.MARKET_PRICE) {
            // f5c: the guarded lock decides (a concurrent close or a TP/SL may have locked the contracts since the read)
            int locked = direction == ContractOrderDirection.BUY
                    ? memberContractWalletService.freezeUsdtSellPosition(memberContractWallet.getId(), volume)
                    : memberContractWalletService.freezeUsdtBuyPosition(memberContractWallet.getId(), volume);
            if (locked != 1) {
                return MessageResult.error(500, msService.getMessage("WRONG_AMOUNT_COMMISSION"));
            }
        }

        // Simpan order
        orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_ING); // Status order: aktif
        ContractOrderEntrust retObj = contractOrderEntrustService.save(orderEntrust);

        if (retObj != null) {
            // Kirim pesan ke sistem Exchange
            kafkaTemplate.send("swap-order-close", JSON.toJSONString(retObj));


            //Kirim notifikasi perubahan dompet
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("symbol", contractCoin.getSymbol());
            jsonObj.put("walletId", memberContractWallet.getId());
            kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));

            log.info(">>>>>>>>>> Order berhasil dikirim >>>>>>>>>>");
            // Kembalikan hasil
            MessageResult result = MessageResult.success(msService.getMessage("SWAP_SUCCESS"));
            result.setData(retObj);
            return result;
        } else {
            // Kembalikan hasil
            MessageResult result = MessageResult.error(msService.getMessage("SWAP_FAILED"));
            result.setData(null);
            return result;
        }
    }

    private MessageResult placePooled(long memberId, ContractCoin coin, ContractOrderEntrustType entrustType,
                                      ContractOrderDirection direction, ContractOrderType type, BigDecimal triggerPrice,
                                      BigDecimal entrustPrice, BigDecimal volume, BigDecimal leverage,
                                      BigDecimal tp, BigDecimal sl) {
        if (type != ContractOrderType.MARKET_PRICE && entrustPrice == null) {
            return MessageResult.error(msService.getMessage("INPUT_COMMISSION_PRICE"));
        }
        ContractOrderEntrust order = new ContractOrderEntrust();
        String[] symbols = coin.getSymbol().split("/");
        order.setContractId(coin.getId());
        order.setMemberId(memberId); // Session identity only; place checks the current member under the account transaction.
        order.setSymbol(coin.getSymbol());
        order.setBaseSymbol(symbols[1]);
        order.setCoinSymbol(symbols[0]);
        order.setDirection(direction);
        order.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
        order.setVolume(volume);
        order.setTradedVolume(BigDecimal.ZERO);
        order.setTradedPrice(BigDecimal.ZERO);
        order.setPrincipalUnit("USDT");
        order.setCreateTime(DateUtil.getTimeMillis());
        order.setType(type);
        order.setTriggerPrice(type == ContractOrderType.SPOT_LIMIT ? triggerPrice : null);
        order.setEntrustPrice(type == ContractOrderType.MARKET_PRICE && entrustPrice == null ? BigDecimal.ZERO : entrustPrice);
        order.setEntrustType(entrustType);
        order.setTriggeringTime(0L);
        order.setProfitAndLoss(BigDecimal.ZERO);
        order.setIsFromSpot(type == ContractOrderType.SPOT_LIMIT ? 1 : 0);
        order.setTpPrice(tp != null && tp.signum() == 0 ? null : tp);
        order.setSlPrice(sl != null && sl.signum() == 0 ? null : sl);
        try {
            ContractOrderEntrust saved = sharedUsdtFuturesService.place(order, coin, leverage);
            if (saved == null) return MessageResult.error(msService.getMessage("SWAP_FAILED"));
            publishPooledOrder(saved);
            return MessageResult.getSuccessInstance(msService.getMessage("SWAP_SUCCESS"), saved);
        } catch (SwapFundsService.FundsException e) {
            return pooledError(msService, e);
        }
    }

    private void publishPooledOrder(ContractOrderEntrust order) {
        // The service has committed; Kafka only wakes the matcher. Price ticks also recover missed wakeups.
        if (order.getStatus() != ContractOrderEntrustStatus.ENTRUST_ING) return;
        String topic = order.getEntrustType() == ContractOrderEntrustType.OPEN ? "swap-order-open" : "swap-order-close";
        try {
            kafkaTemplate.send(topic, JSON.toJSONString(order));
        } catch (RuntimeException e) {
            log.warn("Pooled order {} committed without Kafka wakeup", order.getId(), e);
        }
    }

    /**
     * Tutup posisi sekali klik (tutup semua pada harga pasar)
     * @param authMember
     * @param contractCoinId
     * @param type 0: tutup posisi long pada harga pasar; 1: tutup posisi short pada harga pasar; 2: tutup posisi long + short pada harga pasar
     * @return
     */
    @RequestMapping("close-all")
    public MessageResult closeAll(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, Long contractCoinId, Integer type) {
        Assert.notNull(contractCoinId, msService.getMessage("CONTRACT_ID"));
        if (type == null || type < 0 || type > 2) return MessageResult.error(msService.getMessage("CLOSING_TYPE"));

        ContractCoin contractCoin = contractCoinService.findOne(contractCoinId);
        Assert.notNull(contractCoin, msService.getMessage("CONTRACT_NOT_EXIST"));
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            try {
                List<ContractOrderEntrust> orders = sharedUsdtFuturesService.closeAll(authMember.getId(), contractCoin, type);
                orders.forEach(this::publishPooledOrder);
                return MessageResult.getSuccessInstance(msService.getMessage("SWAP_SUCCESS"), orders.size() == 1 ? orders.get(0) : orders);
            } catch (SwapFundsService.FundsException e) {
                return pooledError(msService, e);
            }
        }
        Member member = memberService.findOne(authMember.getId());
        Assert.notNull(member, msService.getMessage("ACCOUNT_NOT_EXIST"));
        MessageResult stale = staleGuard(contractCoin.getSymbol()); // close-all is a market close
        if (stale != null) return stale;

        MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        Assert.notNull(wallet, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));

        BigDecimal volumeBuy = BigDecimal.ZERO;
        BigDecimal volumeSell = BigDecimal.ZERO;
        // 1. Hitung biaya penutupan posisi (jumlah kontrak * nilai nominal kontrak * tarif biaya pembukaan posisi)
        BigDecimal closeFee = BigDecimal.ZERO;
        if(type == 0) { // Tutup posisi long
            // Periksa apakah posisi long ada
            if(wallet.getUsdtFrozenBuyPosition().compareTo(BigDecimal.ZERO) > 0) {
                return MessageResult.error(msService.getMessage("CANCEL_CLOSING_ORDERS1"));
            }
            if(wallet.getUsdtBuyPosition().compareTo(BigDecimal.ZERO) <= 0) {
                return MessageResult.error(msService.getMessage("NO_LONG_ORDER"));
            }
            volumeBuy = wallet.getUsdtBuyPosition();
        }else if(type == 1) {
            if(wallet.getUsdtFrozenSellPosition().compareTo(BigDecimal.ZERO) > 0) {
                return MessageResult.error(msService.getMessage("CANCEL_CLOSING_ORDERS2"));
            }
            if(wallet.getUsdtSellPosition().compareTo(BigDecimal.ZERO) <= 0) {
                return MessageResult.error(msService.getMessage("NO_SHORT_ORDER"));
            }
            volumeSell = wallet.getUsdtSellPosition();
        }else if(type == 2){
            if(wallet.getUsdtFrozenSellPosition().compareTo(BigDecimal.ZERO) > 0 || wallet.getUsdtFrozenBuyPosition().compareTo(BigDecimal.ZERO) > 0) {
                return MessageResult.error(msService.getMessage("CANCEL_CLOSING_ORDERS3"));
            }
            if(wallet.getUsdtBuyPosition().compareTo(BigDecimal.ZERO) <= 0 && wallet.getUsdtSellPosition().compareTo(BigDecimal.ZERO) <= 0) {
                return MessageResult.error(msService.getMessage("NO_LONG_SHORT_ORDERS"));
            }
            volumeBuy = wallet.getUsdtBuyPosition();
            volumeSell = wallet.getUsdtSellPosition();
        }

        BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(contractCoin.getSymbol()).getNowPrice();

        // Tutup posisi long
        if(type == 0 || type == 2) {
            BigDecimal volume = volumeBuy;

            closeFee = wallet.getUsdtBuyPrincipalAmount().multiply(contractCoin.getCloseFee());
            // Buat order kontrak baru
            ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
            orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
            orderEntrust.setMemberId(member.getId()); // ID pengguna
            orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
            orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
            orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
            orderEntrust.setDirection(ContractOrderDirection.SELL); // Arah penutupan posisi: tutup short/tutup long
            orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
            orderEntrust.setVolume(volume); // Jumlah kontrak untuk menutup posisi
            orderEntrust.setTradedVolume(BigDecimal.ZERO); // Kuantitas yang sudah diperdagangkan
            orderEntrust.setTradedPrice(BigDecimal.ZERO); // Harga eksekusi
            orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
            orderEntrust.setPrincipalAmount(BigDecimal.ZERO); // Jumlah dana jaminan
            orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
            orderEntrust.setType(ContractOrderType.MARKET_PRICE);
            orderEntrust.setTriggerPrice(BigDecimal.ZERO); // Harga pemicu
            orderEntrust.setEntrustPrice(BigDecimal.ZERO); // Harga order
            orderEntrust.setEntrustType(ContractOrderEntrustType.CLOSE); // Tutup posisi
            orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
            orderEntrust.setShareNumber(contractCoin.getShareNumber());
            orderEntrust.setProfitAndLoss(BigDecimal.ZERO); // Laba/rugi (dihitung hanya saat posisi ditutup)
            orderEntrust.setPatterns(wallet.getUsdtPattern()); // Mode posisi
            orderEntrust.setCloseFee(closeFee);
            orderEntrust.setCurrentPrice(currentPrice);
            orderEntrust.setIsBlast(0); // Bukan order likuidasi
            orderEntrust.setIsFromSpot(0);
            orderEntrust.setPrincipalAmount(wallet.getUsdtBuyPrincipalAmount()); // Seluruh dana jaminan posisi long

            if (memberContractWalletService.freezeUsdtBuyPosition(wallet.getId(), volume) != 1) {
                return MessageResult.error(msService.getMessage("CANCEL_CLOSING_ORDERS1"));
            }

            // Simpan order
            orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_ING); // Status order: aktif
            ContractOrderEntrust retObj = contractOrderEntrustService.save(orderEntrust);

            if (retObj != null) {
                // Kirim pesan ke sistem Exchange
                kafkaTemplate.send("swap-order-close", JSON.toJSONString(retObj));

                //Kirim notifikasi perubahan dompet
                JSONObject jsonObj = new JSONObject();
                jsonObj.put("symbol", contractCoin.getSymbol());
                jsonObj.put("walletId", wallet.getId());
                kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));

                log.info(">>>>>>>>>> Order berhasil dikirim >>>>>>>>>>");
                // Kembalikan hasil
                MessageResult result = MessageResult.success(msService.getMessage("SWAP_SUCCESS"));
                result.setData(retObj);
                return result;
            } else {
                // Kembalikan hasil
                MessageResult result = MessageResult.error(msService.getMessage("SWAP_FAILED"));
                result.setData(null);
                return result;
            }
        }


        // Tutup posisi short
        if(type == 1 || type == 2) {
            BigDecimal volume = volumeSell;
            // 1. Hitung biaya penutupan posisi (dana jaminan * tarif biaya pembukaan posisi)
            closeFee = wallet.getUsdtSellPrincipalAmount().multiply(contractCoin.getCloseFee());

            // Buat order kontrak baru
            ContractOrderEntrust orderEntrust = new ContractOrderEntrust();
            orderEntrust.setContractId(contractCoin.getId()); // ID kontrak
            orderEntrust.setMemberId(member.getId()); // ID pengguna
            orderEntrust.setSymbol(contractCoin.getSymbol()); // Simbol pasangan perdagangan
            orderEntrust.setBaseSymbol(contractCoin.getSymbol().split("/")[1]); // Aset kuotasi/aset penyelesaian
            orderEntrust.setCoinSymbol(contractCoin.getSymbol().split("/")[0]); // Simbol aset
            orderEntrust.setDirection(ContractOrderDirection.BUY); // Arah penutupan posisi: tutup short/tutup long
            orderEntrust.setContractOrderEntrustId(GeneratorUtil.getOrderId("CE"));
            orderEntrust.setVolume(volume); // Jumlah kontrak untuk menutup posisi
            orderEntrust.setTradedVolume(BigDecimal.ZERO); // Kuantitas yang sudah diperdagangkan
            orderEntrust.setTradedPrice(BigDecimal.ZERO); // Harga eksekusi
            orderEntrust.setPrincipalUnit("USDT"); // Satuan dana jaminan
            orderEntrust.setPrincipalAmount(BigDecimal.ZERO); // Jumlah dana jaminan
            orderEntrust.setCreateTime(DateUtil.getTimeMillis()); // Waktu pembukaan posisi
            orderEntrust.setType(ContractOrderType.MARKET_PRICE);
            orderEntrust.setTriggerPrice(BigDecimal.ZERO); // Harga pemicu
            orderEntrust.setEntrustPrice(BigDecimal.ZERO); // Harga order
            orderEntrust.setEntrustType(ContractOrderEntrustType.CLOSE); // Tutup posisi
            orderEntrust.setTriggeringTime(0L); // Waktu pemicu, untuk sementara tidak berlaku
            orderEntrust.setShareNumber(contractCoin.getShareNumber());
            orderEntrust.setProfitAndLoss(BigDecimal.ZERO); // Laba/rugi (dihitung hanya saat posisi ditutup)
            orderEntrust.setPatterns(wallet.getUsdtPattern()); // Mode posisi
            orderEntrust.setCloseFee(closeFee);
            orderEntrust.setCurrentPrice(currentPrice);
            orderEntrust.setIsBlast(0); // Bukan order likuidasi
            orderEntrust.setIsFromSpot(0);
            orderEntrust.setPrincipalAmount(wallet.getUsdtSellPrincipalAmount()); // Seluruh dana jaminan posisi long

            if (memberContractWalletService.freezeUsdtSellPosition(wallet.getId(), volume) != 1) {
                return MessageResult.error(msService.getMessage("CANCEL_CLOSING_ORDERS2"));
            }

            // Simpan order
            orderEntrust.setStatus(ContractOrderEntrustStatus.ENTRUST_ING); // Status order: aktif
            ContractOrderEntrust retObj = contractOrderEntrustService.save(orderEntrust);

            if (retObj != null) {
                // Kirim pesan ke sistem Exchange
                kafkaTemplate.send("swap-order-close", JSON.toJSONString(retObj));

                //Kirim notifikasi perubahan dompet
                JSONObject jsonObj = new JSONObject();
                jsonObj.put("symbol", contractCoin.getSymbol());
                jsonObj.put("walletId", wallet.getId());
                kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));

                log.info(">>>>>>>>>> Order berhasil dikirim >>>>>>>>>>");
                // Kembalikan hasil
                MessageResult result = MessageResult.success(msService.getMessage("SWAP_SUCCESS"));
                result.setData(retObj);
                return result;
            } else {
                // Kembalikan hasil
                MessageResult result = MessageResult.error(msService.getMessage("SWAP_FAILED"));
                result.setData(null);
                return result;
            }
        }

        return MessageResult.error(msService.getMessage("UNABLE_CLOSE_POSITION"));
    }

    /**
     * f5c: set, modify or clear the take-profit / stop-loss of the caller's own position.
     * direction BUY = the long, SELL = the short (as on open). tp / sl: a price, or 0 / empty = none (clears it).
     * Long: tp > entry > sl; short mirrored; neither already crossed by the market; the SL short of the liquidation price.
     * Refused on a stale price (the crossed check needs a live one). Allowed for the demo account (it is trading).
     */
    @RequestMapping("tpsl")
    public MessageResult setTpsl(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                 @RequestParam(value = "contractCoinId") Long contractCoinId,
                                 @RequestParam(value = "direction") ContractOrderDirection direction,
                                 @RequestParam(value = "tp", required = false) BigDecimal tp,
                                 @RequestParam(value = "sl", required = false) BigDecimal sl) {
        if (direction != ContractOrderDirection.BUY && direction != ContractOrderDirection.SELL) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        if (contractCoinId == null) return MessageResult.error(msService.getMessage("CONTRACT_NOT_EXIST"));
        ContractCoin coin = contractCoinService.findOne(contractCoinId);
        if (coin == null) return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        if (sharedUsdtFuturesService.handles(coin)) {
            try {
                sharedUsdtFuturesService.setProtection(authMember.getId(), coin, direction, tp, sl);
                return protectionResult(coin, direction, tp, sl);
            } catch (SwapFundsService.FundsException e) {
                return pooledError(msService, e);
            }
        }
        MessageResult stale = staleGuard(coin.getSymbol());
        if (stale != null) return stale;
        // ownership: only the session member's own wallet is ever looked up
        MemberContractWallet w = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), coin);
        boolean isLong = direction == ContractOrderDirection.BUY;
        BigDecimal held = w == null ? BigDecimal.ZERO : isLong ? w.getUsdtBuyPosition().add(w.getUsdtFrozenBuyPosition()) : w.getUsdtSellPosition().add(w.getUsdtFrozenSellPosition());
        if (held.signum() <= 0) return MessageResult.error(500, msService.getMessage("TPSL_NO_POSITION"));
        BigDecimal now = contractCoinMatchFactory.getContractCoinMatch(coin.getSymbol()).getNowPrice();
        MessageResult bad = tpslError(isLong, isLong ? w.getUsdtBuyPrice() : w.getUsdtSellPrice(), tp, sl, w, coin, now);
        if (bad != null) return bad;
        BigDecimal t = tp == null ? BigDecimal.ZERO : tp, s = sl == null ? BigDecimal.ZERO : sl;
        if (memberContractWalletService.setTpsl(w.getId(), isLong, t, s) != 1) {
            return MessageResult.error(500, msService.getMessage("TPSL_NO_POSITION")); // closed in between
        }
        JSONObject jsonObj = new JSONObject();
        jsonObj.put("symbol", coin.getSymbol());
        jsonObj.put("walletId", w.getId());
        kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj)); // the engine reloads its copy
        // The native update bypasses the persistence context; answer with the values written.
        return protectionResult(coin, direction, tp, sl);
    }

    private MessageResult protectionResult(ContractCoin coin, ContractOrderDirection direction, BigDecimal tp, BigDecimal sl) {
        JSONObject data = new JSONObject();
        data.put("contractCoinId", coin.getId());
        data.put("direction", direction.name());
        data.put("tp", tp != null && tp.signum() > 0 ? tp : null);
        data.put("sl", sl != null && sl.signum() > 0 ? sl : null);
        return MessageResult.getSuccessInstance(msService.getMessage("SWAP_SUCCESS"), data);
    }

    /**
     * Batalkan order kontrak
     * @param authMember
     * @param entrustId
     * @return
     */
    @RequestMapping("cancel")
    public MessageResult cancelOrder(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                     Long entrustId
    ) {
        ContractOrderEntrust entrustOrder = entrustId == null ? null : contractOrderEntrustService.findOne(entrustId);
        if(entrustOrder == null) {
            return MessageResult.error(500, msService.getMessage("ORDER_NO_EXIST"));
        }
        if(entrustOrder.getMemberId() == null || entrustOrder.getMemberId() != authMember.getId()) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_OPERATION"));
        }
        if(entrustOrder.getStatus() != ContractOrderEntrustStatus.ENTRUST_ING) {
            return MessageResult.error(500, msService.getMessage("DELEGATE_STATUS_ERROR"));
        }
        if (sharedUsdtFuturesService.isEnabled()) {
            ContractCoin coin = entrustOrder.getContractId() == null ? null : contractCoinService.findOne(entrustOrder.getContractId());
            if (coin == null) return MessageResult.error(msService.getMessage("CONTRACT_NOT_EXIST"));
            if (sharedUsdtFuturesService.handles(coin)) {
                try {
                    sharedUsdtFuturesService.cancel(authMember.getId(), entrustId);
                    return MessageResult.success(msService.getMessage("CANCELLATION_SUCCESSFUL"));
                } catch (SwapFundsService.FundsException e) {
                    return pooledError(msService, e);
                }
            }
        }

        // Kirim pesan ke sistem Exchange
        kafkaTemplate.send("swap-order-cancel", JSON.toJSONString(entrustOrder));

        log.info(">>>>>>>>>> Order berhasil dikirim >>>>>>>>>>");
        // Kembalikan hasil
        MessageResult result = MessageResult.success(msService.getMessage("CANCELLATION_SUCCESSFUL"));
        result.setData(entrustOrder);
        return result;
    }

    /**
     * Batalkan order kontrak (batalkan semua order: limit + bersyarat + pasar)
     * @param authMember
     * @param contractCoinId
     * @return
     */
    @RequestMapping("cancel-all")
    public MessageResult cancelAllOrder(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                        Long contractCoinId
    ) {
        if (contractCoinId == null) return MessageResult.error(msService.getMessage("CONTRACT_ID"));
        ContractCoin coin = null;
        if (sharedUsdtFuturesService.isEnabled()) {
            coin = contractCoinService.findOne(contractCoinId);
            if (coin == null) return MessageResult.error(msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        boolean pooled = sharedUsdtFuturesService.handles(coin);
        List<ContractOrderEntrust> orderList = contractOrderEntrustService.findAllByMemberIdAndContractId(authMember.getId(), contractCoinId);
        if (orderList != null) {
            for (ContractOrderEntrust entrustOrder : orderList) {
                if (entrustOrder.getMemberId() == null || entrustOrder.getMemberId() != authMember.getId()
                        || entrustOrder.getStatus() != ContractOrderEntrustStatus.ENTRUST_ING) continue;
                if (pooled) {
                    try {
                        sharedUsdtFuturesService.cancel(authMember.getId(), entrustOrder.getId());
                    } catch (SwapFundsService.FundsException e) {
                        // An order already filled or cancelled since the read is no longer pending.
                        if (!"DELEGATE_STATUS_ERROR".equals(e.getMessage())) return pooledError(msService, e);
                    }
                } else {
                    kafkaTemplate.send("swap-order-cancel", JSON.toJSONString(entrustOrder));
                }
            }
        }
        log.info(">>>>>>>>>> Pembatalan semua order berhasil diproses >>>>>>>>>>");
        // Kembalikan hasil
        MessageResult result = MessageResult.success(msService.getMessage("CANCELLATION_SUCCESSFUL"));
        return result;
    }

    /**
     * Ambil daftar posisi terbuka
     *
     * @param authMember
     * @return
     */
    @RequestMapping("position-list")
    public MessageResult positionList(@SessionAttribute(SESSION_MEMBER) AuthMember authMember) {
        Member member = memberService.findOne(authMember.getId());
        if (member == null) {
            return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        }
        List<MemberContractWallet> list = memberContractWalletService.findAllByMemberId(authMember.getId());
        if (list == null) {
            return MessageResult.error(500, msService.getMessage("WALLET_NOT_IN"));
        }

        // Hitung ekuitas akun
        for (MemberContractWallet wallet : list) {
            if (sharedUsdtFuturesService.handles(wallet.getContractCoin())) {
                sharedUsdtFuturesService.applyPositionQuote(wallet);
                continue;
            }
            ContractCoinMatch match = contractCoinMatchFactory.getContractCoinMatch(wallet.getContractCoin().getSymbol());
            if (match == null) { wallet.setUsdtTotalProfitAndLoss(null); continue; }
            BigDecimal currentPrice = match.getNowPrice();
            // Hitung ekuitas kontrak berjaminan USDT (posisi long + posisi short)
            BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO;
            // Rumus posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
            if (wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
                usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(currentPrice.divide(wallet.getUsdtBuyPrice(), 4, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber()));
            }

            // Rumus posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
            if (wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
                usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(BigDecimal.ONE.subtract(currentPrice.divide(wallet.getUsdtSellPrice(), 4, BigDecimal.ROUND_DOWN)).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber()));
            }

            wallet.setUsdtTotalProfitAndLoss(usdtTotalProfitAndLoss);
        }

        MessageResult result = MessageResult.success("success");
        result.setData(list);
        return result;
    }

    /**
     * Ambil detail posisi terbuka
     *
     * @param authMember
     * @return
     */
    @RequestMapping("position-detail")
    public MessageResult positionDetail(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, Long contractCoinId) {
        Member member = memberService.findOne(authMember.getId());
        if (member == null) {
            return MessageResult.error(500, msService.getMessage("ACCOUNT_NOT_EXIST"));
        }
        ContractCoin coin = contractCoinService.findOne(contractCoinId);
        if (coin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), coin);
        if (wallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }

        if (sharedUsdtFuturesService.handles(coin)) {
            sharedUsdtFuturesService.applyPositionQuote(wallet);
            return MessageResult.getSuccessInstance("success", wallet);
        }
        // Hitung ekuitas akun
        ContractCoinMatch match = contractCoinMatchFactory.getContractCoinMatch(coin.getSymbol());
        if (match == null) {
            wallet.setUsdtTotalProfitAndLoss(null);
            return MessageResult.getSuccessInstance("success", wallet);
        }
        BigDecimal currentPrice = match.getNowPrice();

        // Hitung ekuitas kontrak berjaminan USDT (posisi long + posisi short)
        BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO;
        // Rumus posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
        if (wallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
            usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(currentPrice.divide(wallet.getUsdtBuyPrice(), 4, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(wallet.getUsdtBuyPosition().add(wallet.getUsdtFrozenBuyPosition())).multiply(wallet.getUsdtShareNumber()));
        }
        // Rumus posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
        if (wallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
            usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(BigDecimal.ONE.subtract(currentPrice.divide(wallet.getUsdtSellPrice(), 4, BigDecimal.ROUND_DOWN)).multiply(wallet.getUsdtSellPosition().add(wallet.getUsdtFrozenSellPosition())).multiply(wallet.getUsdtShareNumber()));
        }

        wallet.setUsdtTotalProfitAndLoss(usdtTotalProfitAndLoss);

        MessageResult result = MessageResult.success("success");
        result.setData(wallet);
        return result;
    }

    /**
     * Ambil daftar order aktif
     *
     * @param authMember
     * @return
     */
    @RequestMapping("current")
    public Page<ContractOrderEntrust> entrustList(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                                  Long contractCoinId, // Pasangan perdagangan kontrak
                                                  int pageNo,
                                                  int pageSize
    ) {
        if (pageNo < 1 || pageNo > 100 || pageSize < 1 || pageSize > 200) throw new IllegalArgumentException("Invalid page");
        return contractOrderEntrustService.queryPageEntrustingOrdersBySymbol(authMember.getId(), contractCoinId, pageNo, pageSize);
    }

    /**
     * Ambil daftar riwayat order
     *
     * @param authMember
     * @return
     */
    @RequestMapping("history")
    public Page<ContractOrderEntrust> entrustListHistory(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                                         Long contractCoinId, // Pasangan perdagangan kontrak
                                                         int pageNo,
                                                         int pageSize
    ) {
        if (pageNo < 1 || pageNo > 100 || pageSize < 1 || pageSize > 200) throw new IllegalArgumentException("Invalid page");
        return contractOrderEntrustService.queryPageEntrustHistoryOrdersBySymbol(authMember.getId(), contractCoinId, pageNo, pageSize);
    }

    /**
     * Periksa apakah mode posisi dapat diganti (margin silang atau margin terisolasi)
     * Periksa apakah ada order dengan margin terisolasi atau silang (jika ada, order tidak dapat diajukan)
     *
     * @param authMember
     * @param targetPattern Mode tujuan (1: margin silang, 2: margin terisolasi)
     * @return
     */
    @RequestMapping("can-switch-pattern")
    public MessageResult canSwitchPattern(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, Long contractCoinId, ContractOrderPattern targetPattern) {
        ContractCoin contractCoin = contractCoinId == null ? null : contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        boolean pooled = sharedUsdtFuturesService.handles(contractCoin);
        if (pooled && targetPattern != ContractOrderPattern.FIXED && targetPattern != ContractOrderPattern.CROSSED) {
            return MessageResult.error(msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        MemberContractWallet wallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (pooled) {
            // Advisory only: the service rechecks under the account lock on switch-pattern.
            if ((wallet != null && (wallet.getUsdtBuyPosition().signum() > 0 || wallet.getUsdtFrozenBuyPosition().signum() > 0
                    || wallet.getUsdtSellPosition().signum() > 0 || wallet.getUsdtFrozenSellPosition().signum() > 0))
                    || contractOrderEntrustService.queryEntrustingOrdersCountByContractCoinId(authMember.getId(), contractCoinId) > 0) {
                return MessageResult.error(msService.getMessage("CLOSE_WITHDRAW"));
            }
            return MessageResult.success("success");
        }
        if (wallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }

        ContractOrderPattern temPattern = targetPattern == ContractOrderPattern.CROSSED ? ContractOrderPattern.FIXED : ContractOrderPattern.CROSSED;
        // Cari semua order aktif
        long sizeEntrustOrder = contractOrderEntrustService.queryEntrustingOrdersCountByContractCoinIdAndPattern(authMember.getId(), contractCoinId, temPattern);
        if (sizeEntrustOrder > 0) {
            return MessageResult.error(500, msService.getMessage("CLOSE_WITHDRAW"));
        }
        MessageResult result = MessageResult.success("success");
        result.setData(null);
        return result;
    }

    /**
     * Ubah mode posisi
     * Karena kontrak ini berjaminan USDT, perubahan mode posisi berlaku untuk semua pasangan perdagangan. Periksa semua order yang modenya berbeda dari mode tujuan untuk menentukan apakah mode posisi dapat diubah.
     *
     * @param authMember
     * @param contractCoinId
     * @param targetPattern
     * @return
     */
    @RequestMapping("switch-pattern")
    public MessageResult switchPattern(@SessionAttribute(SESSION_MEMBER) AuthMember authMember, Long contractCoinId, ContractOrderPattern targetPattern) {
        ContractCoin contractCoin = contractCoinId == null ? null : contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            try {
                sharedUsdtFuturesService.changePattern(authMember.getId(), contractCoin, targetPattern);
                return MessageResult.getSuccessInstance(msService.getMessage("POSITION_MODE1"),
                        memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin));
            } catch (SwapFundsService.FundsException e) {
                return pooledError(msService, e);
            }
        }
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (memberContractWallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }

        if (targetPattern != ContractOrderPattern.FIXED && targetPattern != ContractOrderPattern.CROSSED) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        ContractOrderPattern temPattern = targetPattern == ContractOrderPattern.CROSSED ? ContractOrderPattern.FIXED : ContractOrderPattern.CROSSED;
        // Periksa apakah ada order aktif untuk kontrak ini
        long sizeEntrustOrder = contractOrderEntrustService.queryEntrustingOrdersCountByContractCoinIdAndPattern(authMember.getId(), contractCoinId, temPattern);
        if (sizeEntrustOrder > 0) {
            return MessageResult.error(500, msService.getMessage("CANCEL_FIRST"));
        }

        memberContractWallet.setUsdtPattern(targetPattern);
        memberContractWallet = memberContractWalletService.save(memberContractWallet);

        if (memberContractWallet != null) {

            //Kirim notifikasi perubahan dompet
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("symbol", contractCoin.getSymbol());
            jsonObj.put("walletId", memberContractWallet.getId());
            kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));

            MessageResult result = MessageResult.success(msService.getMessage("POSITION_MODE1"));
            result.setData(memberContractWallet);
            return result;
        } else {
            return MessageResult.error(500, msService.getMessage("POSITION_MODE2"));
        }
    }

    /**
     * Ubah leverage kontrak untuk pasangan perdagangan tertentu
     * Secara teori, penyesuaian leverage kontrak seharusnya melepaskan kelebihan dana jaminan pada order posisi terbuka. Fitur ini belum tersedia di sistem dan dapat ditambahkan bila diperlukan.
     * Penyesuaian kontrak hanya memengaruhi perhitungan jumlah kontrak yang dapat dibuka pengguna dengan dana jaminan yang sama
     *
     * @param authMember
     * @param contractCoinId
     * @param leverage
     * @param direction
     * @return
     */
    @RequestMapping("modify-leverage")
    public MessageResult modifyLeverage(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                        Long contractCoinId,
                                        BigDecimal leverage,
                                        ContractOrderDirection direction) {
        ContractCoin contractCoin = contractCoinId == null ? null : contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            try {
                sharedUsdtFuturesService.changeLeverage(authMember.getId(), contractCoin, leverage);
                return MessageResult.success("success");
            } catch (SwapFundsService.FundsException e) {
                return pooledError(msService, e);
            }
        }
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (memberContractWallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }

        // Periksa apakah leverage kontrak berada dalam rentang yang ditetapkan
        if (contractCoin.getLeverageType() == 1) { // Leverage diskret
            String[] leverageArr = contractCoin.getLeverage().split(",");
            boolean isExist = false;
            for (String str : leverageArr) {
                if (BigDecimal.valueOf(Integer.parseInt(str)).compareTo(leverage) == 0) {
                    isExist = true;
                }
            }
            if (!isExist) {
                return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_NOT_EXIST"));
            }
        } else { // Leverage dalam rentang
            String[] leverageArr = contractCoin.getLeverage().split(",");
            if (leverageArr.length != 2) return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_ERROR"));

            BigDecimal low = BigDecimal.valueOf(Integer.parseInt(leverageArr[0]));
            BigDecimal high = BigDecimal.valueOf(Integer.parseInt(leverageArr[1]));
            if (leverage.compareTo(low) < 0 || leverage.compareTo(high) > 0) {
                return MessageResult.error(500, msService.getMessage("CONTRACT_MULTIPLE_NOT_ALLOWED"));
            }
        }

        // Periksa apakah ada order aktif untuk kontrak ini
        long sizeEntrustOrder = contractOrderEntrustService.queryEntrustingOrdersCountByContractCoinId(authMember.getId(), contractCoinId);
        if (sizeEntrustOrder > 0) {
            return MessageResult.error(500, msService.getMessage("CANCEL_FIRST"));
        }

        // Jika mode saat ini adalah margin terisolasi dan dana jaminan perlu ditambah (leverage kontrak naik), periksa kecukupan dana jaminan
        if (memberContractWallet.getUsdtPattern() == ContractOrderPattern.FIXED) {
            if (direction == ContractOrderDirection.BUY) { // Sesuaikan leverage kontrak untuk posisi long
                if (leverage.compareTo(memberContractWallet.getUsdtBuyLeverage()) > 0) { // Jika leverage kontrak dinaikkan
                    // Hitung dana jaminan
                    BigDecimal needPrinAmount = memberContractWallet.getUsdtBuyPosition().multiply(memberContractWallet.getUsdtShareNumber()).divide(leverage, 8, BigDecimal.ROUND_DOWN);
                    if (needPrinAmount.compareTo(memberContractWallet.getUsdtBuyPrincipalAmount()) > 0) {
                        // Sesuaikan dana jaminan (laporkan kesalahan jika saldo tidak cukup untuk memenuhi dana jaminan)
                        if (memberContractWallet.getUsdtBalance().compareTo(needPrinAmount.subtract(memberContractWallet.getUsdtBuyPrincipalAmount())) < 0) {
                            return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN"));
                        }
                        // Tambah dana jaminan
                        memberContractWalletService.increaseUsdtBuyPrincipalAmount(memberContractWallet.getId(), needPrinAmount.subtract(memberContractWallet.getUsdtBuyPrincipalAmount()));
                    }
                }
                // Penurunan leverage kontrak tidak mengurangi dana jaminan. Hal ini masih bisa dipertimbangkan kembali, tetapi tidak terlalu penting.
                // Sesuaikan leverage kontrak
                memberContractWalletService.modifyUsdtBuyAndSellLeverage(memberContractWallet.getId(), leverage);
            } else { // Sesuaikan leverage kontrak untuk posisi short
                if (leverage.compareTo(memberContractWallet.getUsdtSellLeverage()) > 0) { // Jika leverage kontrak dinaikkan
                    // Hitung dana jaminan
                    BigDecimal needPrinAmount = memberContractWallet.getUsdtSellPosition().multiply(memberContractWallet.getUsdtShareNumber()).divide(leverage, 8, BigDecimal.ROUND_DOWN);
                    if (needPrinAmount.compareTo(memberContractWallet.getUsdtSellPrincipalAmount()) > 0) {
                        // Sesuaikan dana jaminan (laporkan kesalahan jika saldo tidak cukup untuk memenuhi dana jaminan)
                        if (memberContractWallet.getUsdtBalance().compareTo(needPrinAmount.subtract(memberContractWallet.getUsdtSellPrincipalAmount())) < 0) {
                            return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN"));
                        }
                        // Tambah dana jaminan
                        memberContractWalletService.increaseUsdtSellPrincipalAmount(memberContractWallet.getId(), needPrinAmount.subtract(memberContractWallet.getUsdtSellPrincipalAmount()));
                    }
                }
                // Penurunan leverage kontrak tidak mengurangi dana jaminan. Hal ini masih bisa dipertimbangkan kembali, tetapi tidak terlalu penting.
                // Sesuaikan leverage kontrak
                memberContractWalletService.modifyUsdtBuyAndSellLeverage(memberContractWallet.getId(), leverage);
            }
            //Kirim notifikasi perubahan dompet
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("symbol", contractCoin.getSymbol());
            jsonObj.put("walletId", memberContractWallet.getId());
            kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));
        } else {// Jika mode saat ini adalah margin silang, periksa kecukupan dana jaminan berdasarkan harga terbaru
            BigDecimal totalNeedPrin = BigDecimal.ZERO;
            BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(contractCoin.getSymbol()).getNowPrice();
            if (direction == ContractOrderDirection.BUY) { // Sesuaikan leverage kontrak untuk posisi long
                totalNeedPrin = totalNeedPrin.add(memberContractWallet.getUsdtBuyPosition().multiply(memberContractWallet.getUsdtShareNumber()).divide(leverage, 8, BigDecimal.ROUND_DOWN));
            } else {
                totalNeedPrin = totalNeedPrin.add(memberContractWallet.getUsdtSellPosition().multiply(memberContractWallet.getUsdtShareNumber()).divide(leverage, 8, BigDecimal.ROUND_DOWN));
            }

            // Hitung total ekuitas akun
            // Hitung ekuitas kontrak berjaminan USDT (posisi long + posisi short)
            BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO;
            // Rumus posisi long: (harga saat ini / harga pembukaan rata-rata - 1) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
            if (memberContractWallet.getUsdtBuyPrice().compareTo(BigDecimal.ZERO) > 0) {
                usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(currentPrice.divide(memberContractWallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(memberContractWallet.getUsdtBuyPosition()).multiply(memberContractWallet.getUsdtShareNumber()));
            }
            // Rumus posisi short: (1 - harga saat ini / harga pembukaan rata-rata) * (posisi tersedia + posisi dibekukan) * nilai nominal kontrak
            if (memberContractWallet.getUsdtSellPrice().compareTo(BigDecimal.ZERO) > 0) {
                usdtTotalProfitAndLoss = usdtTotalProfitAndLoss.add(BigDecimal.ONE.subtract(currentPrice.divide(memberContractWallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_DOWN)).multiply(memberContractWallet.getUsdtSellPosition()).multiply(memberContractWallet.getUsdtShareNumber()));
            }

            // Jika total dana jaminan yang dibutuhkan lebih besar dari saldo tersedia + dana jaminan posisi long + dana jaminan posisi short
            if (totalNeedPrin.compareTo(usdtTotalProfitAndLoss.add(memberContractWallet.getUsdtBalance()).add(memberContractWallet.getUsdtBuyPrincipalAmount()).add(memberContractWallet.getUsdtSellPrincipalAmount())) > 0) {
                return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN"));
            }

            //Sesuaikan leverage kontrak
            memberContractWalletService.modifyUsdtBuyAndSellLeverage(memberContractWallet.getId(), leverage);
            //Kirim notifikasi perubahan dompet
            JSONObject jsonObj = new JSONObject();
            jsonObj.put("symbol", contractCoin.getSymbol());
            jsonObj.put("walletId", memberContractWallet.getId());
            kafkaTemplate.send("member-wallet-change", JSON.toJSONString(jsonObj));
        }

        MessageResult result = MessageResult.success("success");
        result.setData(null);
        return result;
    }

    /**
     * Sesuaikan dana jaminan
     *
     * @param authMember
     * @param contractCoinId
     * @param principal
     * @param direction
     * @param type           0: tambah, 1: kurangi
     * @return
     */
    @RequestMapping("ajust-principal")
    public MessageResult ajustPrincipal(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                        Long contractCoinId,
                                        BigDecimal principal,
                                        ContractOrderDirection direction,
                                        Integer type) {
        ContractCoin contractCoin = contractCoinId == null ? null : contractCoinService.findOne(contractCoinId);
        if (contractCoin == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_NOT_EXIST"));
        }
        if (sharedUsdtFuturesService.handles(contractCoin)) {
            try {
                sharedUsdtFuturesService.changeMargin(authMember.getId(), contractCoin, direction, type, principal);
                return MessageResult.success("success");
            } catch (SwapFundsService.FundsException e) {
                return pooledError(msService, e);
            }
        }
        MemberContractWallet memberContractWallet = memberContractWalletService.findByMemberIdAndContractCoin(authMember.getId(), contractCoin);
        if (memberContractWallet == null) {
            return MessageResult.error(500, msService.getMessage("CONTRACT_ACCOUNT_NOT_EXIST"));
        }
        if (memberContractWallet.getUsdtPattern() == ContractOrderPattern.CROSSED) {
            return MessageResult.error(500, msService.getMessage("FULL_WAREHOUSE_MODE"));
        }

        // Ambil harga saat ini
        BigDecimal currentPrice = contractCoinMatchFactory.getContractCoinMatch(contractCoin.getSymbol()).getNowPrice();
        if (direction == ContractOrderDirection.BUY) { // Sesuaikan dana jaminan posisi long
            if (type == 1) { // Kurangi dana jaminan
                // Hitung laba/rugi
                BigDecimal pL = currentPrice.divide(memberContractWallet.getUsdtBuyPrice(), 8, BigDecimal.ROUND_DOWN).subtract(BigDecimal.ONE).multiply(memberContractWallet.getUsdtBuyPosition()).multiply(memberContractWallet.getUsdtShareNumber());
                // Jika dana jaminan setelah dikurangi lebih kecil dari dana jaminan yang diperlukan untuk posisi terbuka
                if (memberContractWallet.getUsdtBuyPrincipalAmount().subtract(principal).compareTo(memberContractWallet.getUsdtBuyPrincipalAmount().add(pL)) < 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN_UNABLE_ADJUST"));
                } else {
                    memberContractWalletService.decreaseUsdtBuyPrincipalAmount(memberContractWallet.getId(), principal);
                    return MessageResult.success("success");
                }
            } else { // Langsung tambah dana jaminan
                if (memberContractWallet.getUsdtBalance().compareTo(principal) < 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN_UNABLE_ADJUST"));
                }
                memberContractWalletService.increaseUsdtBuyPrincipalAmount(memberContractWallet.getId(), principal);
                return MessageResult.success("success");
            }
        } else {
            if (type == 1) { // Kurangi dana jaminan
                // Hitung laba/rugi
                BigDecimal pL = BigDecimal.ONE.subtract(currentPrice.divide(memberContractWallet.getUsdtSellPrice(), 8, BigDecimal.ROUND_DOWN)).multiply(memberContractWallet.getUsdtSellPosition()).multiply(memberContractWallet.getUsdtShareNumber());
                // Jika dana jaminan setelah dikurangi lebih kecil dari dana jaminan yang diperlukan untuk posisi terbuka
                if (memberContractWallet.getUsdtSellPrincipalAmount().subtract(principal).compareTo(memberContractWallet.getUsdtSellPrincipalAmount().add(pL)) < 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN_UNABLE_ADJUST"));
                } else {
                    memberContractWalletService.decreaseUsdtSellPrincipalAmount(memberContractWallet.getId(), principal);
                    return MessageResult.success("success");
                }
            } else { // Langsung tambah dana jaminan
                if (memberContractWallet.getUsdtBalance().compareTo(principal) < 0) {
                    return MessageResult.error(500, msService.getMessage("INSUFFICIENT_MARGIN_UNABLE_ADJUST"));
                }
                memberContractWalletService.increaseUsdtSellPrincipalAmount(memberContractWallet.getId(), principal);
                return MessageResult.success("success");
            }
        }
    }
}
package com.rasio.exchange.api.controller;

import com.rasio.exchange.core.entity.ExchangeCoin;
import com.rasio.exchange.core.entity.ExchangeCoinPublishType;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderDetail;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.ExchangeOrderStatus;
import com.rasio.exchange.core.entity.ExchangeOrderType;
import com.rasio.exchange.core.service.ExchangeCoinService;
import com.rasio.exchange.core.service.ExchangeOrderDetailService;
import com.rasio.exchange.core.service.ExchangeOrderService;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.service.CoinService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.SysConstant;

import com.rasio.shared.entity.transform.AuthMember;

import com.rasio.shared.util.MessageResult;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;

/**
 * Kelas pemroses order
 */
@Slf4j
@RestController
@RequestMapping("/order")
public class OrderController {
    @Autowired
    private ExchangeOrderService orderService;
    @Autowired
    private MemberWalletService walletService;
    @Autowired
    private ExchangeCoinService exchangeCoinService;
    @Autowired
    private CoinService coinService;
    @Autowired
    private ExchangeOrderDetailService exchangeOrderDetailService;
    @Value("${exchange.max-cancel-times:-1}")
    private int maxCancelTimes;
    @Autowired
    private LocaleMessageSourceService msService;
    @Autowired
    private MemberService memberService;

    /**
     * Tambahkan order
     * @param authMember
     * @param direction
     * @param symbol
     * @param price
     * @param amount
     * @param type
     *          usedisCount belum digunakan untuk saat ini
     * @return
     */
    @PostMapping("add")
    public MessageResult addOrder(@SessionAttribute(SESSION_MEMBER) AuthMember authMember,
                                    ExchangeOrderDirection direction,String symbol, BigDecimal price,
                                    BigDecimal amount, ExchangeOrderType type) {
        if (direction == null || type == null || symbol == null || amount == null
                || (type == ExchangeOrderType.LIMIT_PRICE && price == null)) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        if (type == ExchangeOrderType.MARKET_PRICE) price = BigDecimal.ZERO;
        Member member = memberService.findOne(authMember.getId());
        if (member == null) return MessageResult.error(500, msService.getMessage("OPERATION_FORBIDDEN"));

        //Periksa apakah pengguna dilarang berdagang
        if(member.getTransactionStatus().equals(BooleanEnum.IS_FALSE)){
            return MessageResult.error(500,msService.getMessage("CANNOT_TRADE"));
        }
        ExchangeOrder order = new ExchangeOrder();
        //Periksa apakah harga limit yang dimasukkan kurang dari 0
        if (price.compareTo(BigDecimal.ZERO) <= 0 && type == ExchangeOrderType.LIMIT_PRICE) {
            return MessageResult.error(500, msService.getMessage("EXORBITANT_PRICES"));
        }
        //Periksa apakah kuantitas kurang dari 0
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return MessageResult.error(500, msService.getMessage("NUMBER_OF_ILLEGAL"));
        }
        //Ambil informasi pasangan perdagangan berdasarkan nama pasangan (symbol)
        ExchangeCoin exchangeCoin = exchangeCoinService.findBySymbol(symbol);
        if (exchangeCoin == null) {
            return MessageResult.error(500, msService.getMessage("NONSUPPORT_COIN"));
        }
        if(exchangeCoin.getEnable() != 1 || exchangeCoin.getExchangeable() != 1) {
        	return MessageResult.error(500, msService.getMessage("COIN_FORBIDDEN"));
        }
        // Penjualan tidak diizinkan
        if(exchangeCoin.getEnableSell() == BooleanEnum.IS_FALSE && direction == ExchangeOrderDirection.SELL){
            return MessageResult.error(500, msService.getMessage("STOP_SELLING"));
        }

        // Pembelian tidak diizinkan
        if(exchangeCoin.getEnableBuy() == BooleanEnum.IS_FALSE && direction == ExchangeOrderDirection.BUY){
            return MessageResult.error(500,  msService.getMessage("STOP_BUYING"));
        }

        //Ambil aset kuotasi
        String baseCoin = exchangeCoin.getBaseSymbol();
        //Ambil aset dasar
        String exCoin = exchangeCoin.getCoinSymbol();
        Coin coin;
        //Cari informasi aset berdasarkan arah transaksi
        if (direction == ExchangeOrderDirection.SELL) {
            coin = coinService.findByUnit(exCoin);
        } else {
            coin = coinService.findByUnit(baseCoin);
        }
        if (coin == null) {
            return MessageResult.error(500, msService.getMessage("NONSUPPORT_COIN"));
        }
        // Batasi eksponen sebelum setScale; nilai akhir harus dapat disimpan persis.
        if (price.scale() < -16 || price.scale() > 32 || amount.scale() < -16 || amount.scale() > 32
                || price.precision() > 40 || amount.precision() > 40
                || exchangeCoin.getBaseCoinScale() < 0 || exchangeCoin.getBaseCoinScale() > 8
                || exchangeCoin.getCoinScale() < 0 || exchangeCoin.getCoinScale() > 8) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        price = price.setScale(exchangeCoin.getBaseCoinScale(), BigDecimal.ROUND_DOWN);
        //Batasi kuantitas dan presisi order
        if (direction == ExchangeOrderDirection.BUY && type == ExchangeOrderType.MARKET_PRICE) {
            amount = amount.setScale(exchangeCoin.getBaseCoinScale(), BigDecimal.ROUND_DOWN);
            //Terapkan batas minimum nilai transaksi
            if (amount.compareTo(exchangeCoin.getMinTurnover()) < 0) {
                return MessageResult.error(500, msService.getMessage("LOWEST_TURNOVER") + exchangeCoin.getMinTurnover());
            }
        } else {
            amount = amount.setScale(exchangeCoin.getCoinScale(), BigDecimal.ROUND_DOWN);
            //Terapkan rentang volume eksekusi
            if(exchangeCoin.getMaxVolume()!=null&&exchangeCoin.getMaxVolume().compareTo(BigDecimal.ZERO)!=0
                    &&exchangeCoin.getMaxVolume().compareTo(amount)<0){
                return MessageResult.error(msService.getMessage("AMOUNT_OVER_SIZE")+" "+exchangeCoin.getMaxVolume());
            }
            if(exchangeCoin.getMinVolume()!=null&&exchangeCoin.getMinVolume().compareTo(BigDecimal.ZERO)!=0
                    &&exchangeCoin.getMinVolume().compareTo(amount)>0){
                return MessageResult.error(msService.getMessage("AMOUNT_TOO_SMALL")+" "+exchangeCoin.getMinVolume());
            }
        }
        if (price.compareTo(BigDecimal.ZERO) <= 0 && type == ExchangeOrderType.LIMIT_PRICE) {
            return MessageResult.error(500, msService.getMessage("EXORBITANT_PRICES"));
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return MessageResult.error(500, msService.getMessage("NUMBER_OF_ILLEGAL"));
        }
        BigDecimal max = BigDecimal.TEN.pow(10);
        if (price.compareTo(max) >= 0 || amount.compareTo(max) >= 0 || price.multiply(amount).compareTo(max) >= 0) {
            return MessageResult.error(500, msService.getMessage("ILLEGAL_ARGUMENT"));
        }
        MemberWallet baseCoinWallet = walletService.findByCoinUnitAndMemberId(baseCoin, member.getId());
        MemberWallet exCoinWallet = walletService.findByCoinUnitAndMemberId(exCoin, member.getId());
        if (baseCoinWallet == null || exCoinWallet == null) {
            return MessageResult.error(500, msService.getMessage("NONSUPPORT_COIN"));
        }
        if (baseCoinWallet.getIsLock() == BooleanEnum.IS_TRUE || exCoinWallet.getIsLock() == BooleanEnum.IS_TRUE) {
            return MessageResult.error(500, msService.getMessage("WALLET_LOCKED"));
        }
        //Jika ada batas harga jual minimum, harga order tidak boleh lebih rendah dari batas itu dan order jual harga pasar dilarang
        if (direction == ExchangeOrderDirection.SELL && exchangeCoin.getMinSellPrice().compareTo(BigDecimal.ZERO) > 0
                && ((price.compareTo(exchangeCoin.getMinSellPrice()) < 0) || type == ExchangeOrderType.MARKET_PRICE)) {
            return MessageResult.error(500, msService.getMessage("FLOOR_PRICE") + exchangeCoin.getMinSellPrice());
        }
        // Jika ada batas harga beli maksimum, harga order tidak boleh lebih tinggi dari batas itu dan order beli harga pasar dilarang
        if(direction == ExchangeOrderDirection.BUY && exchangeCoin.getMaxBuyPrice().compareTo(BigDecimal.ZERO) > 0
        		&& ((price.compareTo(exchangeCoin.getMaxBuyPrice()) > 0) || type == ExchangeOrderType.MARKET_PRICE)) {
        	return MessageResult.error(500, msService.getMessage("PRICE_CEILING") + exchangeCoin.getMaxBuyPrice());
        }
        //Periksa apakah order beli dan jual harga pasar diaktifkan
        if (type == ExchangeOrderType.MARKET_PRICE) {
            if (exchangeCoin.getEnableMarketBuy() == BooleanEnum.IS_FALSE && direction == ExchangeOrderDirection.BUY) {
                return MessageResult.error(500, msService.getMessage("NO_MARKET_PRICE_BUY"));
            } else if (exchangeCoin.getEnableMarketSell() == BooleanEnum.IS_FALSE && direction == ExchangeOrderDirection.SELL) {
                return MessageResult.error(500, msService.getMessage("NO_MARKET_PRICE_SELL"));
            }
        }
        //Batasi jumlah order
        if (exchangeCoin.getMaxTradingOrder() > 0 && orderService.findCurrentTradingCount(member.getId(), symbol, direction) >= exchangeCoin.getMaxTradingOrder()) {
            return MessageResult.error(500, msService.getMessage("MAXIMUM_QUANTITY") + exchangeCoin.getMaxTradingOrder());
        }
        
        // Pembatasan order dalam program penjualan kilat (pengguna tidak dapat memasang order beli sebelum program dimulai)
        SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
        // Dalam mode penjualan kilat, order beli tidak dapat dipasang sebelum program dimulai. Hanya administrator yang dapat memasang order jual
        if(exchangeCoin.getPublishType() == ExchangeCoinPublishType.QIANGGOU) {
        	// Order dalam mode penjualan kilat
        	try {
        		if(currentTime < dateTimeFormat.parse(exchangeCoin.getStartTime()).getTime()) {
        			if(direction == ExchangeOrderDirection.BUY) {
		        		// Penjualan kilat belum dimulai
						if(currentTime < dateTimeFormat.parse(exchangeCoin.getStartTime()).getTime()) {
							return MessageResult.error(500, msService.getMessage("ACTIVITY_NOT_STARTED"));
						}
        			}else {
        				// Angka 2 di sini adalah ID pengguna administrator
            			if(member.getId() != 2) {
    						return MessageResult.error(500, msService.getMessage("UNABLE_TO_PLACE_BUY_ORDER"));
    					}
        			}
        		}else {
        			// Selama program berlangsung, order jual dan order harga pasar tidak boleh dipasang
        			if(currentTime < dateTimeFormat.parse(exchangeCoin.getEndTime()).getTime()) {
        				if(direction == ExchangeOrderDirection.SELL) {
        					return MessageResult.error(500, msService.getMessage("UNABLE_TO_PLACE_SELL_ORDER"));
        				}
        				if(type == ExchangeOrderType.MARKET_PRICE){
        					return MessageResult.error(500, msService.getMessage("ITS_NOT_MARKETABLE"));
        				}
        			}else {
        				// Order tidak boleh dipasang selama periode penyelesaian
						if(currentTime < dateTimeFormat.parse(exchangeCoin.getClearTime()).getTime()) {
							return MessageResult.error(500, msService.getMessage("WINDING_UP"));
						}
        			}
        		}
			} catch (ParseException e) {
				e.printStackTrace();
				return MessageResult.error(500,msService.getMessage("EXAPI_UNKNOWN_ERROR0"));
			}
        }
        // Pembatasan order dalam mode alokasi proporsional (tidak seorang pun boleh memasang order sebelum program dimulai)
        if(exchangeCoin.getPublishType() == ExchangeCoinPublishType.FENTAN) {
        	try {

				if(currentTime < dateTimeFormat.parse(exchangeCoin.getStartTime()).getTime()) {
					// UNABLE_TO_PLACE_BUY_ORDER
					return MessageResult.error(500, msService.getMessage("ACTIVITY_NOT_STARTED"));
				}else {
					// Setelah program dimulai dan sebelum berakhir, order jual dilarang dan nilai order harus memenuhi ketentuan
					if(currentTime < dateTimeFormat.parse(exchangeCoin.getEndTime()).getTime()) {
						if(direction == ExchangeOrderDirection.SELL) {
							return MessageResult.error(500, msService.getMessage("ACTIVITY_STARTED_CANT_SELL"));
						}else {
							if(type == ExchangeOrderType.MARKET_PRICE) {
								return MessageResult.error(500, msService.getMessage("ITS_NOT_MARKETABLE"));
							}else {
								if(price.compareTo(exchangeCoin.getPublishPrice()) != 0) {
									return MessageResult.error(500, msService.getMessage("ORDER_PRICE")+exchangeCoin.getPublishPrice());
								}
							}
						}
					}else {
						// Selama periode penyelesaian, pengguna biasa tidak dapat memasang order. Hanya pengguna dengan ID administrator yang dapat memasangnya
						if(currentTime < dateTimeFormat.parse(exchangeCoin.getClearTime()).getTime()) {
							// Angka 2 dan 10001 di sini adalah ID pengguna administrator
							if(member.getId() != 2 && member.getId() != 10001) {
								return MessageResult.error(500, msService.getMessage("WINDING_UP"));
							}else {
								if(price.compareTo(exchangeCoin.getPublishPrice()) != 0) {
									return MessageResult.error(500, msService.getMessage("ORDER_PRICE")+exchangeCoin.getPublishPrice());
								}
								if(direction == ExchangeOrderDirection.BUY) {
									return MessageResult.error(500, msService.getMessage("PERIOD_LIQUIDATION"));
								}
							}
						}
					}
				}
			} catch (ParseException e) {
				e.printStackTrace();
				return MessageResult.error(500,msService.getMessage("EXAPI_UNKNOWN_ERROR1"));
			}
        }
        order.setMemberId(member.getId());
        order.setSymbol(symbol);
        order.setBaseSymbol(baseCoin);
        order.setCoinSymbol(exCoin);
        order.setType(type);
        order.setDirection(direction);
        if(order.getType() == ExchangeOrderType.MARKET_PRICE){
            order.setPrice(BigDecimal.ZERO);
        }
        else{
            order.setPrice(price);
        }
        order.setUseDiscount("0");
        //Untuk order beli limit, amount adalah total nilai transaksi yang ditetapkan pengguna
        order.setAmount(amount);

        MessageResult mr = orderService.addOrder(member.getId(), order);
        if (mr.getCode() != 0) {
            return MessageResult.error(500, msService.getMessage("ORDER_FAILED") + mr.getMessage());
        }
        MessageResult result = MessageResult.success(msService.getMessage("EXAPI_SUCCESS"));
        result.setData(order.getOrderId());
        return result;
    }


    /**
     * Riwayat order
     */
    @RequestMapping("history")
    public Page<ExchangeOrder> historyOrder(@SessionAttribute(SESSION_MEMBER) AuthMember member, String symbol, int pageNo, int pageSize) {
        Page<ExchangeOrder> page = orderService.findHistory(member.getId(), symbol, pageNo, pageSize);
        /*
        page.getContent().forEach(exchangeOrder -> {
            //Ambil detail eksekusi transaksi
            exchangeOrder.setDetail(exchangeOrderDetailService.findAllByOrderId(exchangeOrder.getOrderId()));
        });
        */
        return page;
    }

    /**
     * Riwayat order di halaman akun
     */
    @RequestMapping("personal/history")
    public ResponseEntity<Page<ExchangeOrder>> personalHistoryOrder(@SessionAttribute(SESSION_MEMBER) AuthMember member,
                                                    @RequestParam(value = "symbol" ,required = false) String symbol,
                                                    @RequestParam(value = "type",required = false) ExchangeOrderType type,
                                                    @RequestParam(value = "status" ,required = false) ExchangeOrderStatus status,
                                                    @RequestParam(value = "startTime",required = false) String startTime,
                                                    @RequestParam(value = "endTime",required = false) String endTime,
                                                    @RequestParam(value = "direction",required = false) ExchangeOrderDirection direction,
                                                    @RequestParam(value = "pageNo",defaultValue = "1") int pageNo,
                                                    @RequestParam(value = "pageSize",defaultValue = "10") int pageSize,
                                                    @RequestParam(value = "includeFills", defaultValue = "false") boolean includeFills) {

        if (pageNo < 1 || pageNo > 100 || pageSize < 1 || pageSize > (includeFills ? 20 : 200)) {
            return ResponseEntity.badRequest().build();
        }
        Page<ExchangeOrder> page = orderService.findPersonalHistory(member.getId(), symbol, type, status, startTime, endTime,direction, pageNo, pageSize);
        if (includeFills) {
            page.getContent().forEach(order -> order.setDetail(exchangeOrderDetailService.findAllByOrderId(order.getOrderId())));
        }
        return ResponseEntity.ok(page);
    }


    /**
     * Order aktif di halaman akun
     * @param member
     * @param symbol
     * @param type
     * @param startTime
     * @param endTime
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping("personal/current")
    public Page<ExchangeOrder> personalCurrentOrder(@SessionAttribute(SESSION_MEMBER) AuthMember member,
                                                    @RequestParam(value = "symbol",required = false) String symbol,
                                                    @RequestParam(value = "type",required = false) ExchangeOrderType type,
                                                    @RequestParam(value = "startTime",required = false) String startTime,
                                                    @RequestParam(value = "endTime",required = false) String endTime,
                                                    @RequestParam(value = "direction",required = false) ExchangeOrderDirection direction,
                                                    @RequestParam(value = "pageNo",defaultValue = "1") int pageNo,
                                                    @RequestParam(value = "pageSize",defaultValue = "10") int pageSize) {
        if (pageNo < 1 || pageNo > 100 || pageSize < 1 || pageSize > 200) {
            throw new IllegalArgumentException("Invalid page");
        }
        Page<ExchangeOrder> page = orderService.findPersonalCurrent(member.getId(), symbol,type,startTime,endTime, direction, pageNo, pageSize);
        page.getContent().forEach(exchangeOrder -> {
            //Ambil detail eksekusi transaksi
            BigDecimal tradedAmount = BigDecimal.ZERO;
            BigDecimal turnover = BigDecimal.ZERO;
            List<ExchangeOrderDetail> details = exchangeOrderDetailService.findAllByOrderId(exchangeOrder.getOrderId());
            exchangeOrder.setDetail(details);
            for (ExchangeOrderDetail trade : details) {
                tradedAmount = tradedAmount.add(trade.getAmount());
                turnover = turnover.add(trade.getTurnover());
            }
            exchangeOrder.setTradedAmount(tradedAmount);
            exchangeOrder.setTurnover(turnover);
        });
        return page;
    }

    /**
     * Order aktif
     *
     * @param member
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping("current")
    public Page<ExchangeOrder> currentOrder(@SessionAttribute(SESSION_MEMBER) AuthMember member, String symbol, int pageNo, int pageSize) {
        Page<ExchangeOrder> page = orderService.findCurrent(member.getId(), symbol, pageNo, pageSize);
        page.getContent().forEach(exchangeOrder -> {
            //Ambil detail eksekusi transaksi
            BigDecimal tradedAmount = BigDecimal.ZERO;
            BigDecimal turnover = BigDecimal.ZERO;
            List<ExchangeOrderDetail> details = exchangeOrderDetailService.findAllByOrderId(exchangeOrder.getOrderId());
            exchangeOrder.setDetail(details);
            for (ExchangeOrderDetail trade : details) {
                tradedAmount = tradedAmount.add(trade.getAmount());
                turnover = turnover.add(trade.getTurnover());
            }
            exchangeOrder.setTradedAmount(tradedAmount);
            exchangeOrder.setTurnover(turnover);
        });
        return page;
    }

    /**
     * Cari rincian eksekusi order
     *
     * @param member
     * @param orderId
     * @return
     */
    @RequestMapping("detail/{orderId}")
    public ResponseEntity<List<ExchangeOrderDetail>> orderDetails(@SessionAttribute(SESSION_MEMBER) AuthMember member, @PathVariable String orderId) {
        ExchangeOrder order = orderService.findOne(orderId);
        if (order == null || order.getMemberId() != member.getId()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(exchangeOrderDetailService.findAllByOrderId(orderId));
    }

    /**
     * Batalkan order
     * @param member
     * @param orderId
     * @return
     */
    @PostMapping("cancel/{orderId}")
    public MessageResult cancelOrder(@SessionAttribute(SESSION_MEMBER) AuthMember member, @PathVariable String orderId) {
        ExchangeOrder order = orderService.findOne(orderId);

        if (order == null || order.getMemberId() != member.getId()) {
            return MessageResult.error(500, msService.getMessage("OPERATION_FORBIDDEN"));
        }
        if (order.getStatus() != ExchangeOrderStatus.TRADING) {
            return MessageResult.error(500, msService.getMessage("ORDER_STATUS_ERROR"));
        }
        // Order tidak dapat dibatalkan selama periode penyelesaian program
        ExchangeCoin exchangeCoin = exchangeCoinService.findBySymbol(order.getSymbol());
        if (exchangeCoin == null) return MessageResult.error(500, msService.getMessage("COIN_FORBIDDEN"));
        if(exchangeCoin.getPublishType() != ExchangeCoinPublishType.NONE) {
            SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
        	try {
        		// Berada di antara waktu berakhirnya program dan waktu berakhirnya periode penyelesaian
				if(currentTime > dateTimeFormat.parse(exchangeCoin.getEndTime()).getTime() &&
				   currentTime < dateTimeFormat.parse(exchangeCoin.getClearTime()).getTime()) {
					return MessageResult.error(500, msService.getMessage("CANNOT_CANCEL_ORDER"));
				}
			} catch (ParseException e) {
				e.printStackTrace();
				return MessageResult.error(500, msService.getMessage("EXAPI_UNKNOWN_ERROR3"));
			}
        }
        if (maxCancelTimes > 0 && orderService.findTodayOrderCancelTimes(member.getId(), order.getSymbol()) >= maxCancelTimes) {
            return MessageResult.error(500, msService.getMessage("CANCELLED") + maxCancelTimes + msService.getMessage("SECOND"));
        }
        orderService.requestCancel(order.getOrderId());
        return MessageResult.success(msService.getMessage("EXAPI_SUCCESS"));
    }

    /**
     * Ambil batas waktu pemasangan order
     * @return
     */
    @GetMapping("/time_limit")
    public MessageResult userAddExchangeTimeLimit(){
        MessageResult mr = new MessageResult();
        mr.setCode(0);
        mr.setMessage("EXAPI_SUCCESS");
        mr.setData(SysConstant.USER_ADD_EXCHANGE_ORDER_TIME_LIMIT_EXPIRE_TIME);
        return mr;
    }
}

package com.rasio.account.controller;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static org.springframework.util.Assert.hasText;

import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.controller.BaseController;
import com.rasio.shared.entity.Activity;
import com.rasio.shared.entity.ActivityOrder;
import com.rasio.shared.entity.Coin;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.ActivityOrderService;
import com.rasio.shared.service.ActivityService;
import com.rasio.shared.service.CoinService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.MessageResult;

@RestController
@RequestMapping("activity")
public class ActivityController  extends BaseController {
	@Autowired
    private ActivityService activityService;
	
	@Autowired
    private ActivityOrderService activityOrderService;
    
	@Autowired
    private LocaleMessageSourceService sourceService;
	
	@Autowired
    private RedisTemplate redisTemplate;
	
	@Autowired
    private MemberService memberService;
	
	@Autowired
    private CoinService coinService;
	
	@Autowired
    private MemberWalletService walletService;
	
	private SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
	
    @RequestMapping("page-query")
    public MessageResult page(int pageNo, int pageSize, int step) {
    	MessageResult mr = new MessageResult();
        Page<Activity> all = activityService.queryByStep(pageNo, pageSize, step);
        mr.setCode(0);
        mr.setData(all);
        return mr;
    }
    
    @RequestMapping("detail")
    public MessageResult detail(Long id) {
        Activity detail = activityService.findOne(id);
        Assert.notNull(detail, "validate id!");
        return success(detail);
    }
    
    @RequestMapping("attend")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult attendActivity(@SessionAttribute(SESSION_MEMBER) AuthMember user,
    									BigDecimal amount,
    									Long activityId,
    									String code, 
    									String aims) {
    	
    	if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return MessageResult.error(500, sourceService.getMessage("NUMBER_OF_ILLEGAL"));
        }
    	Assert.notNull(activityId, "valid activity id");
    	// Periksa apakah kode verifikasi benar
    	hasText(code, sourceService.getMessage("MISSING_VERIFICATION_CODE"));
        hasText(aims, sourceService.getMessage("MISSING_PHONE_OR_EMAIL"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        Member member = memberService.findOne(user.getId());
        if (member.getEmail() != null && aims.equals(member.getEmail())) {
            Object info = valueOperations.get(SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + member.getEmail());
            if (!info.toString().equals(code)) {
                return MessageResult.error(sourceService.getMessage("VERIFICATION_CODE_INCORRECT"));
            } else {
                valueOperations.getOperations().delete(SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + member.getEmail());
            }
        }else if (member.getMobilePhone() != null && aims.equals(member.getMobilePhone())) {
            Object info = valueOperations.get(SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + member.getMobilePhone());
            if ( info==null ||!info.toString().equals(code)) {
                return MessageResult.error(sourceService.getMessage("VERIFICATION_CODE_INCORRECT"));
            } else {
                valueOperations.getOperations().delete(SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + member.getMobilePhone());
            }
        } else  {
            return MessageResult.error(sourceService.getMessage("ACTIVITY_ATTEND_FAIL"));
        }
        
        // Periksa apakah identitas sudah diverifikasi
//        if(member.getMemberLevel()== MemberLevelEnum.GENERAL){
//            return MessageResult.error(500,"Silakan verifikasi identitas terlebih dahulu");
//        }
        
        //Periksa apakah pengguna dilarang berdagang
        if(member.getTransactionStatus().equals(BooleanEnum.IS_FALSE)){
            return MessageResult.error(sourceService.getMessage("CANNOT_TRADE"));
        }
        
        // Periksa apakah kegiatan tersedia
        Activity activity = activityService.findOne(activityId);
        Assert.notNull(activity, sourceService.getMessage("ACTIVITY_NOT_EXIST"));

        // Periksa apakah jumlah pengguna yang diundang langsung (tingkat 1) memenuhi syarat
        if(activity.getLeveloneCount() > 0) {
        	if(member.getFirstLevel() < activity.getLeveloneCount()) {
        		return MessageResult.error(500, sourceService.getMessage("ACTIVITY_FIRST_DISSATISFY")+activity.getLeveloneCount());
        	}
        }
        // Periksa mesin penambangan cloud
        if(activity.getType() == 5) {
        	if(amount.intValue() < 1) {
        		return MessageResult.error(sourceService.getMessage("ACTIVITY_NUMBER_INCORRECT"));
        	}
        }
        //Periksa apakah jenis kegiatan sudah benar
        if(activity.getType() == 1 || activity.getType() == 2 || activity.getType() == 0) {
        	return MessageResult.error(sourceService.getMessage("ACTIVITY_GO_EXCHANGE"));
        }
        // Periksa apakah kegiatan sedang berlangsung
        if(activity.getStep() != 1) {
        	return MessageResult.error(sourceService.getMessage("ACTIVITY_STATUS_NOT_IN_PROGRESS"));
        }
        // Periksa apakah waktu saat ini masih dalam periode kegiatan
        long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
        try {
			if(dateTimeFormat.parse(activity.getEndTime()).getTime() < currentTime) {
				return MessageResult.error(sourceService.getMessage("ACTIVITY_STATUS_FINISH"));
			}
			if(dateTimeFormat.parse(activity.getStartTime()).getTime() > currentTime) {
				return MessageResult.error(sourceService.getMessage("ACTIVITY_STATUS_NOT_START"));
			}
		} catch (ParseException e) {
			e.printStackTrace();
			return MessageResult.error("UNKNOWN ERROR！Code：9901");
		}
        
        // Untuk pembelian terbuka, periksa apakah jumlahnya melebihi jumlah maksimum yang ditawarkan
        if(activity.getType() == 4 || activity.getType() == 5) {
        	if(activity.getTradedAmount().compareTo(activity.getTotalSupply()) >= 0) {
        		return MessageResult.error(sourceService.getMessage("ACTIVITY_SUM_NUM_LIMIT"));
        	}
        }
        // Jumlah minimum penukaran / jumlah minimum penguncian aset
    	if(activity.getMinLimitAmout().compareTo(BigDecimal.ZERO) > 0) {
    		if(activity.getMinLimitAmout().compareTo(amount) > 0) {
    			return MessageResult.error(sourceService.getMessage("ACTIVITY_NUM_LOW_LIMIT"));
    		}
    	}
    	if(activity.getMaxLimitAmout().compareTo(BigDecimal.ZERO) > 0 || activity.getLimitTimes() > 0) {
	    	// Jumlah maksimum penukaran / jumlah maksimum penguncian aset (ambil dulu jumlah yang sudah dipesan)
	    	List<ActivityOrder> orderDetailList = activityOrderService.findAllByActivityIdAndMemberId(member.getId(), activityId);
	    	BigDecimal alreadyAttendAmount = BigDecimal.ZERO;
	    	int alreadyAttendTimes = 0;
	    	if(orderDetailList != null) {
	    		alreadyAttendTimes = orderDetailList.size();
	    		for(int i = 0; i < orderDetailList.size(); i++) {
	    			if(activity.getType() == 3) {
	    				alreadyAttendAmount = alreadyAttendAmount.add(orderDetailList.get(i).getFreezeAmount());
	    			}else {
	    				alreadyAttendAmount = alreadyAttendAmount.add(orderDetailList.get(i).getAmount());
	    			}
	    		}
	    	}
	    	// Batas maksimum jumlah pembelian
	    	if(activity.getMaxLimitAmout().compareTo(BigDecimal.ZERO) > 0) {
		    	if(alreadyAttendAmount.add(amount).compareTo(activity.getMaxLimitAmout()) > 0) {
		    		return MessageResult.error(sourceService.getMessage("ACTIVITY_NUM_HIGH_LIMIT"));
		    	}
	    	}
	    	// Batas jumlah kali pembelian per orang
	    	if(activity.getLimitTimes() > 0) {
	    		if(activity.getLimitTimes() < alreadyAttendTimes + 1) {
	    			return MessageResult.error(sourceService.getMessage("ACTIVITY_BUY_LIMIT"));
	    		}
	    	}
    	}
    	
    	// Periksa persyaratan kepemilikan aset
    	if(activity.getHoldLimit().compareTo(BigDecimal.ZERO) > 0 && activity.getHoldUnit() != null && activity.getHoldUnit() != "") {
    		MemberWallet holdCoinWallet = walletService.findByCoinUnitAndMemberId(activity.getHoldUnit(), member.getId());
    		if (holdCoinWallet == null) {
                return MessageResult.error(sourceService.getMessage("ACTIVITY_WALLET_NOT_EXIST"));
            }
    		if(holdCoinWallet.getIsLock().equals(BooleanEnum.IS_TRUE)){
                return MessageResult.error(sourceService.getMessage("ACTIVITY_POSITION_WALLET_LOCKING"));
            }
    		if(holdCoinWallet.getBalance().compareTo(activity.getHoldLimit()) < 0) {
    			return MessageResult.error( activity.getHoldUnit() +sourceService.getMessage("ACTIVITY_POSITION_NUM_NOT"));
    		}
    	}
    	
        // Periksa apakah jenis aset tersebut tersedia
        Coin coin;
        coin = coinService.findByUnit(activity.getAcceptUnit());
        if (coin == null) {
            return MessageResult.error(sourceService.getMessage("NONSUPPORT_COIN"));
        }
        
        // Periksa apakah dompet bisa digunakan
        MemberWallet acceptCoinWallet = walletService.findByCoinUnitAndMemberId(activity.getAcceptUnit(), member.getId());
        if (acceptCoinWallet == null || acceptCoinWallet == null) {
            return MessageResult.error(sourceService.getMessage("NONSUPPORT_COIN"));
        }
        if(acceptCoinWallet.getIsLock().equals(BooleanEnum.IS_TRUE)){
            return MessageResult.error(sourceService.getMessage("ACTIVITY_WALLET_LOCKING"));
        }
        
        // Periksa apakah saldo mencukupi
        BigDecimal totalAcceptCoinAmount = BigDecimal.ZERO;
        if(activity.getType() == 3) { // Alokasi berdasarkan kepemilikan aset
        	totalAcceptCoinAmount = amount.setScale(activity.getAmountScale(), BigDecimal.ROUND_HALF_DOWN);
        }else if(activity.getType() == 4) {  // Pembelian terbuka
        	totalAcceptCoinAmount = activity.getPrice().multiply(amount).setScale(activity.getAmountScale(), BigDecimal.ROUND_HALF_DOWN);
        }else if(activity.getType() == 5) {  // Pembelian mesin penambangan
        	totalAcceptCoinAmount = activity.getPrice().multiply(amount).setScale(activity.getAmountScale(), BigDecimal.ROUND_HALF_DOWN);
        }else if(activity.getType() == 6) { // Pembelian dengan penguncian aset
            // Jumlah aset yang dikunci dan biaya partisipasi sudah disimpan
            totalAcceptCoinAmount = amount.add(activity.getLockedFee()).setScale(activity.getAmountScale(), BigDecimal.ROUND_HALF_DOWN);
        }

        if(acceptCoinWallet.getBalance().compareTo(totalAcceptCoinAmount) < 0){
        	return MessageResult.error(sourceService.getMessage("INSUFFICIENT_COIN") + activity.getAcceptUnit());
        }
        
        ActivityOrder activityOrder = new ActivityOrder();
        activityOrder.setActivityId(activityId);
        if(activity.getType() == 3) {
        	activityOrder.setAmount(BigDecimal.ZERO);
        	activityOrder.setFreezeAmount(totalAcceptCoinAmount); // Jumlah aset yang dibekukan (nilai ini hanya perlu ditetapkan untuk alokasi berdasarkan kepemilikan aset)
        }else if(activity.getType() == 4) {
        	activityOrder.setAmount(amount); // Jumlah aktual dalam order
        	activityOrder.setFreezeAmount(BigDecimal.ZERO);
        }else if(activity.getType() == 5) {
        	activityOrder.setAmount(amount); // Jumlah aktual dalam order
        	activityOrder.setFreezeAmount(BigDecimal.ZERO);
        }else if(activity.getType() == 6){
            activityOrder.setAmount(amount); // Jumlah aset yang benar-benar dikunci
            activityOrder.setFreezeAmount(totalAcceptCoinAmount); // Aset yang dibekukan di sini mencakup jumlah aset yang benar-benar dikunci oleh pengguna dan biaya partisipasi
        }else{
        	activityOrder.setAmount(BigDecimal.ZERO);
        	activityOrder.setFreezeAmount(BigDecimal.ZERO);
        }
        activityOrder.setBaseSymbol(activity.getAcceptUnit());
        activityOrder.setCoinSymbol(activity.getUnit());
        activityOrder.setCreateTime(DateUtil.getCurrentDate());
        activityOrder.setMemberId(member.getId());
        activityOrder.setPrice(activity.getPrice());
        activityOrder.setState(1); //Belum tereksekusi
        activityOrder.setTurnover(totalAcceptCoinAmount);//Nilai ini menjadi acuan untuk membekukan atau mendebit aset. Dalam kegiatan penguncian aset, nilai ini adalah jumlah aset yang diikutsertakan
        activityOrder.setType(activity.getType());
        
        MessageResult mr = activityOrderService.saveActivityOrder(member.getId(), activityOrder);
        
        if (mr.getCode() != 0) {
            return MessageResult.error(500, sourceService.getMessage("ACTIVITY_ATTEND_FAIL") + mr.getMessage());
        }else {
        	return MessageResult.success(sourceService.getMessage("ACTIVITY_ATTEND_SUCCESS"));
        }
    }
    
    @RequestMapping("getmemberrecords")
    public MessageResult getMemberRecordsByActivityId(@SessionAttribute(SESSION_MEMBER) AuthMember user, Long activityId) {
    	
    	Assert.notNull(activityId, "valid activity id");
    	List<ActivityOrder> orderList = activityOrderService.findAllByActivityIdAndMemberId(user.getId(), activityId);

    	return success(orderList);
    }
    
    /**
     * Ambil semua order terkait partisipasi pengguna
     * @param user
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping("getmyorders")
    public MessageResult getMemberOrders(@SessionAttribute(SESSION_MEMBER) AuthMember user, @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo, @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
    	
    	Assert.notNull(user, "valid user");
    	Page<ActivityOrder> orderList = activityOrderService.finaAllByMemberId(user.getId(), pageNo, pageSize);
    	for(int i = 0; i < orderList.getContent().size(); i++) {
    		Activity item = activityService.findOne(orderList.getContent().get(i).getActivityId());
    		if(item != null) {
    			orderList.getContent().get(i).setActivityName(item.getTitle());
    		}
    	}
    	return success(orderList);
    }
}

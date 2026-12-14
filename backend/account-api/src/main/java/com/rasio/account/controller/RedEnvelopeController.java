package com.rasio.account.controller;

import com.rasio.shared.controller.BaseController;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static com.rasio.shared.util.MessageResult.error;
import static com.rasio.shared.util.MessageResult.success;
import static org.springframework.util.Assert.isTrue;
import static org.springframework.util.Assert.notNull;

import java.math.BigDecimal;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import javax.annotation.Resource;

import org.apache.shiro.util.Assert;
import org.apache.shiro.util.ByteSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.rasio.shared.annotation.AccessLog;
import com.rasio.shared.constant.AdminModule;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.Country;
import com.rasio.shared.entity.Location;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.RedEnvelope;
import com.rasio.shared.entity.RedEnvelopeDetail;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.event.MemberEvent;
import com.rasio.shared.service.CoinService;
import com.rasio.shared.service.CountryService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberPromotionService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberTransactionService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.RedEnvelopeDetailService;
import com.rasio.shared.service.RedEnvelopeService;
import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.GeneratorUtil;
import com.rasio.shared.util.IdWorkByTwitter;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.util.ValidateUtil;
import com.rasio.shared.vendor.provider.SMSProvider;
import com.rasio.shared.vo.MemberPromotionStasticVO;

/**
 * Angpao
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 19 Maret 2020
 */
@RestController
@RequestMapping(value = "/redenvelope")
public class RedEnvelopeController extends BaseController{
	
	@Autowired
	private com.rasio.shared.storage.StorageConfig storageConfig;

	@Autowired
	private RedEnvelopeService redEnvelopeService;
	
	@Autowired
	private RedEnvelopeDetailService redEnvelopeDetailService;
	
	@Autowired
    private MemberPromotionService memberPromotionService;
	
    @Autowired
    private MemberService memberService;
    
    @Autowired
    private MemberWalletService memberWalletService;

    @Autowired
    private MemberTransactionService memberTransactionService;
    
    @Resource
    private LocaleMessageSourceService localeMessageSourceService;
    
    @Autowired
    private CoinService coinService;
    
    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private IdWorkByTwitter idWorkByTwitter;
    
    @Autowired
    private MemberEvent memberEvent;
    
    @Autowired
    private SMSProvider smsProvider;
    
    @Autowired
    private CountryService countryService;
    
    private Random rand = new Random();
    
	/**
     * Lihat detail angpao (cari berdasarkan nomor angpao, bukan ID)
     * @param envelopeNo
     * @return
     */
    @RequestMapping(value = "/query")
    private MessageResult envelopeDetail(@RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo,
    		@RequestParam(value = "code", defaultValue = "") String code) {
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	if(StringUtils.hasText(code)) {
    		Member member = memberService.findMemberByPromotionCode(code);
    		if(member != null) {
    			if(StringUtils.hasText(member.getMobilePhone())) {
    				redEnvelope.setInviteUser(member.getMobilePhone().substring(0, 3) + "****" + member.getMobilePhone().substring(7, member.getMobilePhone().length()));
    			}
    			redEnvelope.setInviteUserAvatar(member.getAvatar());
    		}
    	}
    	return success(redEnvelope);
    }
    
    /**
     * Detail klaim angpao
     * @param envelopeId
     * @param pageNo
     * @param pageSize
     * @return
     */
    @PostMapping("/query-detail")
    @AccessLog(module = AdminModule.REDENVELOPE, operation = "Lihat detail klaim angpao RedEnvelopeController")
    public MessageResult envelopeDetailList(@RequestParam(value = "envelopeId", defaultValue = "0") Long envelopeId,
    		@RequestParam(value = "pageNo", defaultValue = "0") Integer pageNo,
    		@RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
    	
    	Page<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelope(envelopeId, pageNo, pageSize);
    	for(int i = 0; i < detailList.getContent().size(); i++) {
    		detailList.getContent().get(i).setUserIdentify(detailList.getContent().get(i).getUserIdentify().substring(0, 3) 
    				+ "****"
    				+ detailList.getContent().get(i).getUserIdentify().substring(7, 11) );
    	}
        return success(detailList);
    }
    
    /**
     * Ambil semua dompet yang dikirim pengguna
     * @param envelopeNo
     * @return
     */
    @RequestMapping(value = "/myenvelope")
    private MessageResult envelopeList(@SessionAttribute(SESSION_MEMBER) AuthMember member,
    		@RequestParam(value = "pageNo", defaultValue = "0") Integer pageNo,
    		@RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
    	
    	Assert.notNull(member, "Pengguna tidak valid.");
    	Page<RedEnvelope> redEnvelopeList = redEnvelopeService.findByMember(member.getId(), pageNo.intValue(), pageSize.intValue());
    	Assert.notNull(redEnvelopeList, "Tidak ada angpao.");
    	
    	return success(redEnvelopeList);
    }
    
    /**
     * Angpao yang berhasil saya klaim
     * @param member
     * @param envelopeNo
     * @return
     */
    @RequestMapping(value = "/myreceive")
    private MessageResult envelopeList(@SessionAttribute(SESSION_MEMBER) AuthMember member,
    		@RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo) {
    	
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	
    	// Periksa apakah pengguna ada
    	Member authMember = memberService.findOne(member.getId());
    	Assert.notNull(authMember, "Tindakan tidak diizinkan.");
    	
    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), member.getId());
    	
    	return success(detailList);
    }
    
    /**
     * Sisa kesempatan klaim (hanya terlihat oleh pengguna yang sudah login)
     * @param member
     * @param envelopeNo
     * @return
     */
    @RequestMapping(value = "/lefttimes")
    private MessageResult leftTimes(@SessionAttribute(SESSION_MEMBER) AuthMember member,
    		@RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo) {
    	int times = 0;
    	// Periksa apakah angpao ada
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	
    	// Periksa apakah pengguna ada
    	Member authMember = memberService.findOne(member.getId());
    	Assert.notNull(authMember, "Tindakan tidak diizinkan.");
    	
    	if(redEnvelope.getState() == 1) {
    		return error("Angpao ini sudah habis diklaim.");
    	}
    	
    	if(redEnvelope.getState() == 2) {
    		return error("Angpao ini sudah kedaluwarsa.");
    	}
    	
    	if(redEnvelope.getState() == 0) {
	    	// Periksa apakah angpao kedaluwarsa. Ada dua kemungkinan: 1. Kedaluwarsa dan sudah habis diklaim; 2. Kedaluwarsa dan masih ada sisa yang belum diklaim
	    	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
	    	if(currentTime >= (redEnvelope.getCreateTime().getTime() + redEnvelope.getExpiredHours() * 60 * 60 * 1000)) {
	    		if(redEnvelope.getReceiveCount() < redEnvelope.getCount()) {
	    			return error("Angpao ini sudah kedaluwarsa.");
		    	}else {
		    		return error("Angpao ini sudah habis diklaim.");
		    	}
	    	}
	    	
	    	// Periksa apakah angpao sudah habis diklaim
	    	if(redEnvelope.getReceiveCount() >= redEnvelope.getCount()) {
    			return error("Angpao ini sudah habis diklaim.");
	    	}
    	}
    	
    	// Periksa apakah angpao sudah pernah diklaim (setiap undangan menambah satu kesempatan klaim)
    	// 0: Undangan tidak menambah kesempatan klaim
    	// 1: Undangan menambah kesempatan klaim
    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), member.getId());
    	if(detailList != null && detailList.size() > 0) {
    		if(redEnvelope.getInvite() == 0) {
    			return success(0);
    		}
	    	if(redEnvelope.getInvite() == 1) {
	    		// Lihat riwayat undangan
	    		Date endDate = new Date();
	    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
	    		if(inviteList.size() <= detailList.size()) {
	    			return success(0);
	    		}else {
	    			return success(inviteList.size() - detailList.size());
	    		}
	    	}
    	}else {
    		if(redEnvelope.getInvite() == 0) {
    			return success(1);
    		}
	    	if(redEnvelope.getInvite() == 1) {
	    		// Lihat riwayat undangan
	    		Date endDate = new Date();
	    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
	    		if(inviteList.size() == 0) {
	    			return success(1); // Belum pernah mengklaim dan belum pernah mengundang siapa pun
	    		}else {
	    			return success(inviteList.size() + 1); // Belum pernah mengklaim dan telah mengundang orang dalam periode tersebut
	    		}
	    	}
    	}
    	return success(0);
    }
    /**
     * Klaim oleh pengguna yang sudah login (biasanya di pusat angpao, termasuk di aplikasi)
     * @param member
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping(value = "/receivelogin")
    private MessageResult receiveEnvelopeLogin(@SessionAttribute(SESSION_MEMBER) AuthMember member,
    		@RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo) {
    	
    	// Periksa apakah angpao ada
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	
    	// Periksa apakah pengguna ada
    	Member authMember = memberService.findOne(member.getId());
    	Assert.notNull(authMember, "Tindakan tidak diizinkan.");
    	
    	if(redEnvelope.getState() == 1) {
    		return error("Angpao ini sudah habis diklaim.");
    	}
    	
    	if(redEnvelope.getState() == 2) {
    		return error("Angpao ini sudah kedaluwarsa.");
    	}
    	
    	if(redEnvelope.getState() == 0) {
	    	// Periksa apakah angpao kedaluwarsa. Ada dua kemungkinan: 1. Kedaluwarsa dan sudah habis diklaim; 2. Kedaluwarsa dan masih ada sisa yang belum diklaim
	    	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
	    	if(currentTime >= (redEnvelope.getCreateTime().getTime() + redEnvelope.getExpiredHours() * 60 * 60 * 1000)) {
	    		if(redEnvelope.getReceiveCount() < redEnvelope.getCount()) {
	    			return error("Angpao ini sudah kedaluwarsa.");
		    	}else {
		    		return error("Angpao ini sudah habis diklaim.");
		    	}
	    	}
	    	
	    	// Periksa apakah angpao sudah habis diklaim
	    	if(redEnvelope.getReceiveCount() >= redEnvelope.getCount()) {
    			return error("Angpao ini sudah habis diklaim.");
	    	}
    	}
    	
    	// Periksa apakah angpao sudah pernah diklaim (setiap undangan menambah satu kesempatan klaim)
    	// 0: Undangan tidak menambah kesempatan klaim
    	// 1: Undangan menambah kesempatan klaim
    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), member.getId());
    	if(detailList != null && detailList.size() > 0) {
    		if(redEnvelope.getInvite() == 0) {
    			return error("Anda sudah pernah mengklaim angpao ini.");
    		}
	    	if(redEnvelope.getInvite() == 1) {
	    		// Lihat riwayat undangan
	    		Date endDate = new Date();
	    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
	    		if(inviteList.size() <= detailList.size()) {
	    			return error("Belum ada teman baru yang diundang, jadi angpao belum bisa diklaim.");
	    		}
	    	}
    	}
    	
    	// Jalankan proses klaim angpao
    	// 1. Tentukan nominal angpao
    	BigDecimal redAmount = BigDecimal.ZERO;
    	
    	if(redEnvelope.getType() == 0) {
    		// Angpao dengan nominal acak
    		BigDecimal leftAmount = redEnvelope.getTotalAmount().subtract(redEnvelope.getReceiveAmount());
    		if(redEnvelope.getCount() - redEnvelope.getReceiveCount() == 1) {
    			// Untuk klaim terakhir, gunakan sisa nominal
    			redAmount = leftAmount;
    		}else {
	    		// Jika jumlah klaim maksimum melebihi jumlah yang tersisa, gunakan jumlah yang tersisa sebagai angka acak
	    		BigDecimal randSeed = redEnvelope.getMaxRand().compareTo(leftAmount) > 0 ? leftAmount : redEnvelope.getMaxRand();
	    		redAmount = randSeed.divide( new BigDecimal(rand.nextInt(1000) + 2), 6, BigDecimal.ROUND_HALF_DOWN); // Buat angpao dengan nominal acak
    		}
    	}else if(redEnvelope.getType() == 1){
    		// Angpao dengan nominal tetap
    		redAmount = redEnvelope.getTotalAmount().divide(new BigDecimal(redEnvelope.getCount()), 6, BigDecimal.ROUND_HALF_DOWN);
    	}
    	
    	// Melebihi total nominal angpao
    	if(redAmount.add(redEnvelope.getReceiveAmount()).compareTo(redEnvelope.getTotalAmount()) > 0) {
    		return error("Angpao gagal diklaim. Coba lagi.");
    	}
    	
    	// Tambahkan aset ke saldo pengguna
        MemberWallet memberWallet = memberWalletService.findByCoinUnitAndMemberId(redEnvelope.getUnit(), member.getId());
        Assert.notNull(memberWallet, "Terjadi kesalahan pada dompet. Hubungi administrator.");
        memberWallet.setBalance(memberWallet.getBalance().add(redAmount));

        // Tambahkan catatan aset
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setFee(BigDecimal.ZERO);
        memberTransaction.setAmount(redAmount);
        memberTransaction.setMemberId(memberWallet.getMemberId());
        memberTransaction.setSymbol(redEnvelope.getUnit());
        memberTransaction.setType(TransactionType.RED_IN);
        memberTransaction.setCreateTime(DateUtil.getCurrentDate());
        memberTransaction.setRealFee("0");
        memberTransaction.setDiscountFee("0");
        memberTransaction= memberTransactionService.save(memberTransaction);
        
        // Tambahkan catatan klaim angpao
        RedEnvelopeDetail detailRecord = new RedEnvelopeDetail();
        detailRecord.setAmount(redAmount);
        detailRecord.setCate(0); // Klaim bukan oleh bot. Jika ditandai sebagai bot, atur nilai ini agar lebih besar dari 0
        detailRecord.setMemberId(member.getId());
        detailRecord.setEnvelopeId(redEnvelope.getId());
        detailRecord.setCreateTime(DateUtil.getCurrentDate());
        detailRecord.setUserIdentify(member.getMobilePhone());
        detailRecord.setCate(0); // Bukan bot
        redEnvelopeDetailService.save(detailRecord);
        
        // Perbarui tabel utama angpao
        redEnvelope.setReceiveCount(redEnvelope.getReceiveCount() + 1);
        redEnvelope.setReceiveAmount(redEnvelope.getReceiveAmount().add(redAmount));
        redEnvelopeService.saveAndFlush(redEnvelope);
        
    	return success(detailRecord);
    }
    
    /**
     * Klaim angpao (masukkan nomor ponsel dan kode verifikasi di halaman promosi)
     * @param member
     * @param envelopeNo
     * @return
     * @throws Exception 
     */
    @RequestMapping(value = "/receive")
    @Transactional(rollbackFor = Exception.class)
    private MessageResult receiveEnvelope(String phone, String verifyCode, String promotionCode,
    								   @RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo) throws Exception {
    	Member member = null;
    	if(!memberService.phoneIsExist(phone)) {
	    	ValueOperations valueOperations = redisTemplate.opsForValue();
	        Object code =valueOperations.get(SysConstant.PHONE_RECEIVE_ENVELOPE_PREFIX + phone);
	        isTrue(!memberService.phoneIsExist(phone), localeMessageSourceService.getMessage("PHONE_ALREADY_EXISTS"));
	        isTrue(!memberService.usernameIsExist(phone), localeMessageSourceService.getMessage("USERNAME_ALREADY_EXISTS"));
	        if (StringUtils.hasText(promotionCode.trim())) {
	        	isTrue(memberService.userPromotionCodeIsExist(promotionCode), localeMessageSourceService.getMessage("USER_PROMOTION_CODE_EXISTS"));        	
	        }
	        // Periksa apakah kode verifikasi SMS ada
	        notNull(code, localeMessageSourceService.getMessage("VERIFICATION_CODE_NOT_EXISTS"));
	        if (!code.toString().equals(verifyCode)) {
	            return error(localeMessageSourceService.getMessage("VERIFICATION_CODE_INCORRECT"));
	        } else {
	            valueOperations.getOperations().delete(SysConstant.PHONE_RECEIVE_ENVELOPE_PREFIX + phone);
	        }
	        // Angka acak yang tidak boleh berulang
	        String loginNo = String.valueOf(idWorkByTwitter.nextId());
	        // Salt
	        String credentialsSalt = ByteSource.Util.bytes(loginNo).toHex();
	        // Buat kata sandi
	        String generatePWD = phone.substring(7, 11) + GeneratorUtil.getNonceString(4).toLowerCase(); // 4 digit terakhir nomor ponsel + 4 karakter acak
	        smsProvider.sendCustomMessage(phone, "Selamat, pendaftaran berhasil! Kata sandi masuk bawaan：" + generatePWD + ", silakan ubah setelah masuk!");
	        String password = Md5.md5Digest(generatePWD + credentialsSalt).toLowerCase();
	        Member member1 = new Member();
	        member1.setStatus(CommonStatus.NORMAL);
	        member1.setMemberLevel(MemberLevelEnum.GENERAL);
	        Location location = new Location();
	        location.setCountry("Indonesia");
	        Country country = new Country();
	        country.setZhName("Indonesia");
	        member1.setCountry(country);
	        member1.setLocation(location);
	        member1.setUsername(phone);
	        member1.setPassword(password);
	        member1.setMobilePhone(phone);
	        member1.setSalt(credentialsSalt);
	        member1.setAvatar(storageConfig.getDefaultAvatarUrl());
	        member = memberService.save(member1);
	        if (member != null) {
	        	// Member adalah kelas beranotasi @entity yang langsung dipetakan ke basis data. Karena itu, setPromotionCode di sini langsung disinkronkan ke basis data
	        	member.setPromotionCode(GeneratorUtil.getPromotionCode(member.getId()));
	            memberEvent.onRegisterSuccess(member, promotionCode.trim());
	        } else {
	            return error(localeMessageSourceService.getMessage("REGISTRATION_FAILED"));
	        }
    	}else {
    		ValueOperations valueOperations = redisTemplate.opsForValue();
	        Object code = valueOperations.get(SysConstant.PHONE_RECEIVE_ENVELOPE_PREFIX + phone);
    		// Periksa apakah kode verifikasi SMS ada
	        notNull(code, localeMessageSourceService.getMessage("VERIFICATION_CODE_NOT_EXISTS"));
	        if (!code.toString().equals(verifyCode)) {
	            return error(localeMessageSourceService.getMessage("VERIFICATION_CODE_INCORRECT"));
	        } else {
	            valueOperations.getOperations().delete(SysConstant.PHONE_RECEIVE_ENVELOPE_PREFIX + phone);
	        }
    		member = memberService.findByPhone(phone);
    		if(member == null) {
    			return error(localeMessageSourceService.getMessage("MEMBER_NOT_EXISTS"));
    		}
    	}
    	
    	// Periksa apakah angpao ada
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	
    	// Periksa apakah pengguna ada
    	Member authMember = memberService.findOne(member.getId());
    	Assert.notNull(authMember, "Tindakan tidak diizinkan.");
    	
    	Coin coin = coinService.findByUnit(redEnvelope.getUnit());
    	Assert.notNull(redEnvelope, "Aset untuk angpao ini tidak ditemukan.");
    	
    	if(redEnvelope.getState() == 1) {
    		return error("Angpao ini sudah habis diklaim.");
    	}
    	
    	if(redEnvelope.getState() == 2) {
    		return error("Angpao ini sudah kedaluwarsa.");
    	}
    	
    	if(redEnvelope.getState() == 0) {
	    	// Periksa apakah angpao kedaluwarsa. Ada dua kemungkinan: 1. Kedaluwarsa dan sudah habis diklaim; 2. Kedaluwarsa dan masih ada sisa yang belum diklaim
	    	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
	    	if(currentTime >= (redEnvelope.getCreateTime().getTime() + redEnvelope.getExpiredHours() * 60 * 60 * 1000)) {
	    		if(redEnvelope.getReceiveCount() < redEnvelope.getCount()) {
	    			return error("Angpao ini sudah kedaluwarsa.");
		    	}else {
		    		return error("Angpao ini sudah habis diklaim.");
		    	}
	    	}
	    	
	    	// Periksa apakah angpao sudah habis diklaim
	    	if(redEnvelope.getReceiveCount() >= redEnvelope.getCount()) {
    			return error("Angpao ini sudah habis diklaim.");
	    	}
    	}
    	
    	// Periksa apakah angpao sudah pernah diklaim (setiap undangan menambah satu kesempatan klaim)
    	// 0: Undangan tidak menambah kesempatan klaim
    	// 1: Undangan menambah kesempatan klaim
    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), member.getId());
    	if(detailList != null && detailList.size() > 0) {
    		if(redEnvelope.getInvite() == 0) {
    			return error("Anda sudah pernah mengklaim angpao ini.");
    		}
	    	if(redEnvelope.getInvite() == 1) {
	    		// Lihat riwayat undangan
	    		Date endDate = new Date();
	    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
	    		if(inviteList.size() <= detailList.size()) {
	    			return error("Belum ada teman baru yang diundang, jadi angpao belum bisa diklaim.");
	    		}
	    	}
    	}
    	
    	// Jalankan proses klaim angpao
    	// 1. Tentukan nominal angpao
    	BigDecimal redAmount = BigDecimal.ZERO;
    	
    	if(redEnvelope.getType() == 0) {
    		// Angpao dengan nominal acak
    		BigDecimal leftAmount = redEnvelope.getTotalAmount().subtract(redEnvelope.getReceiveAmount());
    		if(redEnvelope.getCount() - redEnvelope.getReceiveCount() == 1) {
    			// Untuk klaim terakhir, gunakan sisa nominal
    			redAmount = leftAmount;
    		}else {
	    		// Jika jumlah klaim maksimum melebihi jumlah yang tersisa, gunakan jumlah yang tersisa sebagai angka acak
	    		BigDecimal randSeed = redEnvelope.getMaxRand().compareTo(leftAmount) > 0 ? leftAmount : redEnvelope.getMaxRand();
	    		redAmount = randSeed.divide( new BigDecimal(rand.nextInt(1000) + 2), 6, BigDecimal.ROUND_HALF_DOWN); // Buat angpao dengan nominal acak
    		}
    	}else if(redEnvelope.getType() == 1){
    		// Angpao dengan nominal tetap
    		redAmount = redEnvelope.getTotalAmount().divide(new BigDecimal(redEnvelope.getCount()), 6, BigDecimal.ROUND_HALF_DOWN);
    	}
    	
    	// Melebihi total nominal angpao
    	if(redAmount.add(redEnvelope.getReceiveAmount()).compareTo(redEnvelope.getTotalAmount()) > 0) {
    		return error("Angpao gagal diklaim. Coba lagi.");
    	}
    	
    	// Tambahkan aset ke saldo pengguna
        MemberWallet memberWallet = memberWalletService.findByCoinUnitAndMemberId(redEnvelope.getUnit(), member.getId());
        Assert.notNull(memberWallet, "Terjadi kesalahan pada dompet. Hubungi administrator.");
        memberWallet.setBalance(memberWallet.getBalance().add(redAmount));

        // Tambahkan catatan aset
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setFee(BigDecimal.ZERO);
        memberTransaction.setAmount(redAmount);
        memberTransaction.setMemberId(memberWallet.getMemberId());
        memberTransaction.setSymbol(redEnvelope.getUnit());
        memberTransaction.setType(TransactionType.RED_IN);
        memberTransaction.setCreateTime(DateUtil.getCurrentDate());
        memberTransaction.setRealFee("0");
        memberTransaction.setDiscountFee("0");
        memberTransaction= memberTransactionService.save(memberTransaction);
        
        // Tambahkan catatan klaim angpao
        RedEnvelopeDetail detailRecord = new RedEnvelopeDetail();
        detailRecord.setAmount(redAmount);
        detailRecord.setCate(0); // Klaim bukan oleh bot. Jika ditandai sebagai bot, atur nilai ini agar lebih besar dari 0
        detailRecord.setMemberId(member.getId());
        detailRecord.setEnvelopeId(redEnvelope.getId());
        detailRecord.setCreateTime(DateUtil.getCurrentDate());
        detailRecord.setUserIdentify(member.getMobilePhone());
        detailRecord.setCate(0); // Bukan bot
        redEnvelopeDetailService.save(detailRecord);
        
        detailRecord.setPromotionCode(member.getPromotionCode()); // Tetapkan kode promosi
        
        // Perbarui tabel utama angpao
        redEnvelope.setReceiveCount(redEnvelope.getReceiveCount() + 1);
        redEnvelope.setReceiveAmount(redEnvelope.getReceiveAmount().add(redAmount));
        redEnvelopeService.saveAndFlush(redEnvelope);
        
    	return success(detailRecord);
    }
    
    /**
     * Klaim angpao (simulasi klaim, khusus bot)
     * @param member
     * @param envelopeNo
     * @return
     * @throws Exception 
     */
    @RequestMapping(value = "/mockreceivedudalsldds")
    @Transactional(rollbackFor = Exception.class)
    private MessageResult receiveEnvelopeMock(@RequestParam(value = "sign", defaultValue = "") String sign,
    										  @RequestParam(value = "memberId", defaultValue = "") Long memberId,
    								   		  @RequestParam(value = "envelopeNo", defaultValue = "") String envelopeNo) throws Exception {
    	
    	if(!sign.equals("77585211314qazwsx")) {
        	return error(localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        }
    	
    	// Periksa apakah angpao ada
    	Assert.notNull(envelopeNo, "Angpao tidak valid.");
    	RedEnvelope redEnvelope = redEnvelopeService.findByEnvelopeNo(envelopeNo);
    	Assert.notNull(redEnvelope, "Angpao tidak valid.");
    	
    	// Periksa apakah pengguna ada
    	Member authMember = memberService.findOne(memberId);
    	Assert.notNull(authMember, "Tindakan tidak diizinkan.");
    	
    	if(redEnvelope.getState() == 1) {
    		return error("Angpao ini sudah habis diklaim.");
    	}
    	
    	if(redEnvelope.getState() == 2) {
    		return error("Angpao ini sudah kedaluwarsa.");
    	}
    	
    	if(redEnvelope.getState() == 0) {
	    	// Periksa apakah angpao kedaluwarsa. Ada dua kemungkinan: 1. Kedaluwarsa dan sudah habis diklaim; 2. Kedaluwarsa dan masih ada sisa yang belum diklaim
	    	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
	    	if(currentTime >= (redEnvelope.getCreateTime().getTime() + redEnvelope.getExpiredHours() * 60 * 60 * 1000)) {
	    		if(redEnvelope.getReceiveCount() < redEnvelope.getCount()) {
	    			return error("Angpao ini sudah kedaluwarsa.");
		    	}else {
		    		return error("Angpao ini sudah habis diklaim.");
		    	}
	    	}
	    	
	    	// Periksa apakah angpao sudah habis diklaim
	    	if(redEnvelope.getReceiveCount() >= redEnvelope.getCount()) {
    			return error("Angpao ini sudah habis diklaim.");
	    	}
    	}
    	
    	// Periksa apakah angpao sudah pernah diklaim (setiap undangan menambah satu kesempatan klaim)
    	// 0: Undangan tidak menambah kesempatan klaim
    	// 1: Undangan menambah kesempatan klaim
    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), memberId);
    	if(detailList != null && detailList.size() > 0) {
    		if(redEnvelope.getInvite() == 0) {
    			return error("Anda sudah pernah mengklaim angpao ini.");
    		}
	    	if(redEnvelope.getInvite() == 1) {
	    		// Lihat riwayat undangan
	    		Date endDate = new Date();
	    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
	    		if(inviteList.size() <= detailList.size()) {
	    			return error("Belum ada teman baru yang diundang, jadi angpao belum bisa diklaim.");
	    		}
	    	}
    	}
    	
    	// Jalankan proses klaim angpao
    	// 1. Tentukan nominal angpao
    	BigDecimal redAmount = BigDecimal.ZERO;
    	
    	if(redEnvelope.getType() == 0) {
    		// Angpao dengan nominal acak
    		BigDecimal leftAmount = redEnvelope.getTotalAmount().subtract(redEnvelope.getReceiveAmount());
    		if(redEnvelope.getCount() - redEnvelope.getReceiveCount() == 1) {
    			// Untuk klaim terakhir, gunakan sisa nominal
    			redAmount = leftAmount;
    		}else {
	    		// Jika jumlah klaim maksimum melebihi jumlah yang tersisa, gunakan jumlah yang tersisa sebagai angka acak
	    		BigDecimal randSeed = redEnvelope.getMaxRand().compareTo(leftAmount) > 0 ? leftAmount : redEnvelope.getMaxRand();
	    		redAmount = randSeed.divide( new BigDecimal(rand.nextInt(1000) + 2), 6, BigDecimal.ROUND_HALF_DOWN); // Buat angpao dengan nominal acak
    		}
    	}else if(redEnvelope.getType() == 1){
    		// Angpao dengan nominal tetap
    		redAmount = redEnvelope.getTotalAmount().divide(new BigDecimal(redEnvelope.getCount()), 6, BigDecimal.ROUND_HALF_DOWN);
    	}
    	
    	// Melebihi total nominal angpao
    	if(redAmount.add(redEnvelope.getReceiveAmount()).compareTo(redEnvelope.getTotalAmount()) > 0) {
    		return error("Angpao gagal diklaim. Coba lagi.");
    	}
        
        // Tambahkan catatan klaim angpao
        RedEnvelopeDetail detailRecord = new RedEnvelopeDetail();
        detailRecord.setAmount(redAmount);
        detailRecord.setCate(0); // Klaim bukan oleh bot. Jika ditandai sebagai bot, atur nilai ini agar lebih besar dari 0
        detailRecord.setMemberId(memberId);
        detailRecord.setEnvelopeId(redEnvelope.getId());
        detailRecord.setUserIdentify(authMember.getMobilePhone());
        detailRecord.setCreateTime(DateUtil.getCurrentDate());
        detailRecord.setCate(1); // Bot
        redEnvelopeDetailService.save(detailRecord);
        
        // Perbarui tabel utama angpao
        redEnvelope.setReceiveCount(redEnvelope.getReceiveCount() + 1);
        redEnvelope.setReceiveAmount(redEnvelope.getReceiveAmount().add(redAmount));
        redEnvelopeService.saveAndFlush(redEnvelope);
        
    	return success(detailRecord);
    }
    
    /**
     * Kirim kode verifikasi angpao
     *
     * @return
     */
    @PostMapping("/code")
    public MessageResult envelopeCode(String phone, String country, Long envelopeId) throws Exception {
        Assert.notNull(country, localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        Country country1 = countryService.findOne(country);
        Assert.notNull(country1, localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        Assert.notNull(envelopeId, localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        
        RedEnvelope redEnvelope = redEnvelopeService.findById(envelopeId);
    	Assert.notNull(redEnvelope, "Angpao tidak ditemukan.");
    	
    	if(redEnvelope.getState() == 1) {
    		return error("Angpao ini sudah habis diklaim.");
    	}
    	
    	if(redEnvelope.getState() == 2) {
    		return error("Angpao ini sudah kedaluwarsa.");
    	}
    	
    	if(redEnvelope.getState() == 0) {
	    	// Periksa apakah angpao kedaluwarsa. Ada dua kemungkinan: 1. Kedaluwarsa dan sudah habis diklaim; 2. Kedaluwarsa dan masih ada sisa yang belum diklaim
	    	long currentTime = Calendar.getInstance().getTimeInMillis(); // Timestamp saat ini
	    	if(currentTime >= (redEnvelope.getCreateTime().getTime() + redEnvelope.getExpiredHours() * 60 * 60 * 1000)) {
	    		if(redEnvelope.getReceiveCount() < redEnvelope.getCount()) {
	    			return error("Angpao ini sudah kedaluwarsa.");
		    	}else {
		    		return error("Angpao ini sudah habis diklaim.");
		    	}
	    	}
	    	
	    	// Periksa apakah angpao sudah habis diklaim
	    	if(redEnvelope.getReceiveCount() >= redEnvelope.getCount()) {
    			return error("Angpao ini sudah habis diklaim.");
	    	}
    	}
    	Member member = null;
    	if(memberService.phoneIsExist(phone)) {
	    	// Periksa apakah angpao sudah pernah diklaim (setiap undangan menambah satu kesempatan klaim)
	    	// 0: Undangan tidak menambah kesempatan klaim
	    	// 1: Undangan menambah kesempatan klaim
    		member = memberService.findByPhone(phone);
	    	List<RedEnvelopeDetail> detailList = redEnvelopeDetailService.findByEnvelopeIdAndMemberId(redEnvelope.getId(), member.getId());
	    	if(detailList != null && detailList.size() > 0) {
	    		if(redEnvelope.getInvite() == 0) {
	    			return error("Anda sudah pernah mengklaim angpao ini.");
	    		}
		    	if(redEnvelope.getInvite() == 1) {
		    		// Lihat riwayat undangan
		    		Date endDate = new Date();
		    		List<MemberPromotionStasticVO> inviteList = memberPromotionService.getDateRangeRank(0, redEnvelope.getCreateTime(), endDate, 10000); // 10000 di sini adalah limit jumlah orang yang diundang
		    		if(inviteList.size() <= detailList.size()) {
		    			return error("Belum ada teman baru yang diundang, jadi angpao belum bisa diklaim.");
		    		}
		    	}
	    	}
    	}
    	
    	
        ValueOperations valueOperations = redisTemplate.opsForValue();
        String key = SysConstant.PHONE_RECEIVE_ENVELOPE_PREFIX + phone;
        Object code = valueOperations.get(key);
        if (code != null) {
            //Tolak permintaan jika jarak antarpermintaan kurang dari satu menit
            if (!BigDecimalUtils.compare(DateUtil.diffMinute((Date) (valueOperations.get(key + "Time"))), BigDecimal.ONE)) {
                return error(localeMessageSourceService.getMessage("FREQUENTLY_REQUEST"));
            }
        }
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        MessageResult result;
        if ("86".equals(country1.getAreaCode())) {
            Assert.isTrue(ValidateUtil.isMobilePhone(phone.trim()), localeMessageSourceService.getMessage("PHONE_EMPTY_OR_INCORRECT"));
            result = smsProvider.sendVerifyMessage(phone, randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, country1.getAreaCode() + phone);
        }
        if (result.getCode() == 0) {
            valueOperations.getOperations().delete(key);
            valueOperations.getOperations().delete(key + "Time");
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            valueOperations.set(key + "Time", new Date(), 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }
}

package com.rasio.account.controller;

import com.rasio.account.entity.BindBank;
import com.rasio.account.entity.CertifiedBusinessInfo;
import com.rasio.account.entity.MemberAccount;
import com.rasio.account.entity.MemberSecurity;
import com.rasio.otc.infra.LocalOtcPayments;
import com.rasio.shared.constant.AuditStatus;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.RealNameStatus;
import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.BusinessAuthApply;
import com.rasio.shared.entity.BusinessAuthDeposit;
import com.rasio.shared.entity.BusinessCancelApply;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberApplication;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.QMemberApplication;
import com.rasio.shared.service.BusinessAuthApplyService;
import com.rasio.shared.service.BusinessAuthDepositService;
import com.rasio.shared.service.BusinessCancelApplyService;
import com.rasio.shared.service.DepositRecordService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberApplicationService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.util.BindingResultUtil;
import com.rasio.shared.util.GoogleAuthenticatorUtil;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.util.ValidateUtil;




import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.pagination.PageResult;


import com.querydsl.core.types.Predicate;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static com.rasio.shared.constant.BooleanEnum.IS_FALSE;
import static com.rasio.shared.constant.BooleanEnum.IS_TRUE;
import static com.rasio.shared.constant.CertifiedBusinessStatus.*;
import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static org.springframework.util.Assert.*;


/**
 * Verifikasi akun
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-09
 */
@RestController
@RequestMapping("/approve")
@Slf4j
public class ApproveController {

    private static Logger logger = LoggerFactory.getLogger(ApproveController.class);

    @Autowired
    private MemberService memberService;
    @Autowired
    private RedisTemplate redisTemplate;
    @Autowired
    private LocaleMessageSourceService msService;
    @Autowired
    private MemberApplicationService memberApplicationService;
    @Autowired
    private BusinessAuthDepositService businessAuthDepositService;
    @Autowired
    private BusinessCancelApplyService businessCancelApplyService ;
    @Autowired
    private MemberWalletService memberWalletService;
    @Autowired
    private BusinessAuthApplyService businessAuthApplyService;
    @Autowired
    private DepositRecordService depositRecordService;
    @Autowired
    private LocalOtcPayments localPayments;

    private static final RedisScript<Long> GOPAY_ATTEMPT = redisLongScript(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],300) end; return n");
    private static final RedisScript<Long> GOPAY_USE_TOTP = redisLongScript(
            "if redis.call('SET',KEYS[1],'1','EX',90,'NX') then return 1 else return 0 end");

    private static RedisScript<Long> redisLongScript(String source) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(source);
        script.setResultType(Long.class);
        return script;
    }

    /**
     * Atur atau ubah avatar
     *
     * @param user
     * @param url
     * @return
     */
    @RequestMapping("/change/avatar")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult update(@SessionAttribute(SESSION_MEMBER) AuthMember user, String url) {
        Member member = memberService.findOne(user.getId());
        member.setAvatar(url);
        return MessageResult.success();
    }

    /**
     * Pengaturan keamanan
     *
     * @param user
     * @return
     */
    @RequestMapping("/security/setting")
    public MessageResult securitySetting(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        Member member = memberService.findOne(user.getId());
        String idNumber = member.getIdNumber();
        MemberSecurity memberSecurity = MemberSecurity.builder().username(member.getUsername())
                .createTime(member.getRegistrationTime())
                .id(member.getId())
                .emailVerified(StringUtils.isEmpty(member.getEmail()) ? IS_FALSE : IS_TRUE)
                .email(member.getEmail())
                .mobilePhone(member.getMobilePhone())
                .fundsVerified(StringUtils.isEmpty(member.getJyPassword()) ? IS_FALSE : IS_TRUE)
                .loginVerified(IS_TRUE)
                .phoneVerified(StringUtils.isEmpty(member.getMobilePhone()) ? IS_FALSE : IS_TRUE)
//                .realName(member.getRealName())
                .realName(member.getEmail())
                .idCard(StringUtils.isEmpty(idNumber) ? null : idNumber.substring(0, 2) + "**********" + idNumber.substring(idNumber.length() - 2))
//                .realVerified(StringUtils.isEmpty(member.getRealName()) ? IS_FALSE : IS_TRUE)
                .realVerified(IS_TRUE)
                .realAuditing(member.getRealNameStatus().equals(RealNameStatus.AUDITING) ? IS_TRUE : IS_FALSE)
                .avatar(member.getAvatar())
                .accountVerified(localPayments.bankDestination(member) != null || localPayments.profilePhone(member) != null
                        ? IS_TRUE : IS_FALSE)
                .googleStatus(member.getGoogleState())
                .build();
        if (memberSecurity.getRealAuditing().equals(IS_FALSE) && memberSecurity.getRealVerified().equals(IS_FALSE)) {
            List<MemberApplication> memberApplication = memberApplicationService.findLatelyReject(member);
            memberSecurity.setRealNameRejectReason(memberApplication == null||memberApplication.size()==0 ? null : memberApplication.get(0).getRejectReason());
        }
        MessageResult result = MessageResult.success("success");
        result.setData(memberSecurity);
        return result;
    }

    /**
     * Atur kata sandi dana
     *
     * @param jyPassword
     * @param user
     * @return
     */
    @RequestMapping("/transaction/password")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult approveTransaction(String jyPassword, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(jyPassword, msService.getMessage("MISSING_JY_PASSWORD"));
        isTrue(jyPassword.length() >= 6 && jyPassword.length() <= 20, msService.getMessage("JY_PASSWORD_LENGTH_ILLEGAL"));
        Member member = memberService.findOne(user.getId());
        Assert.isNull(member.getJyPassword(), msService.getMessage("REPEAT_SETTING"));
        //Buat hash kata sandi.
        String jyPass = Md5.md5Digest(jyPassword + member.getSalt()).toLowerCase();
        member.setJyPassword(jyPass);
        return MessageResult.success(msService.getMessage("SETTING_JY_PASSWORD"));
    }

    /**
     * Ubah kata sandi dana
     *
     * @param oldPassword
     * @param newPassword
     * @param user
     * @return
     */
    @RequestMapping("/update/transaction/password")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult updateTransaction(String oldPassword, String newPassword, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(oldPassword, msService.getMessage("MISSING_OLD_JY_PASSWORD"));
        hasText(newPassword, msService.getMessage("MISSING_NEW_JY_PASSWORD"));
        isTrue(newPassword.length() >= 6 && newPassword.length() <= 20, msService.getMessage("JY_PASSWORD_LENGTH_ILLEGAL"));
        Member member = memberService.findOne(user.getId());
        isTrue(Md5.md5Digest(oldPassword + member.getSalt()).toLowerCase().equals(member.getJyPassword()), msService.getMessage("ERROR_JYPASSWORD"));
        member.setJyPassword(Md5.md5Digest(newPassword + member.getSalt()).toLowerCase());
        return MessageResult.success(msService.getMessage("SETTING_JY_PASSWORD"));
    }

    /**
     * Setel ulang kata sandi dana
     *
     * @param newPassword
     * @param code
     * @param user
     * @return
     * @throws Exception
     */
    @RequestMapping("/reset/transaction/password")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult resetTransaction(String newPassword, String code, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(newPassword, msService.getMessage("MISSING_NEW_JY_PASSWORD"));
        isTrue(newPassword.length() >= 6 && newPassword.length() <= 20, msService.getMessage("JY_PASSWORD_LENGTH_ILLEGAL"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        String email = user.getEmail();
        String phone= user.getMobilePhone();
        if(!StringUtils.isEmpty(email)){
            phone = email;
        }
        Object cache = valueOperations.get(SysConstant.PHONE_RESET_TRANS_CODE_PREFIX + phone);
        notNull(cache, msService.getMessage("NO_GET_VERIFICATION_CODE"));
        hasText(code, msService.getMessage("MISSING_VERIFICATION_CODE"));
        if (!code.equals(cache.toString())) {
            return MessageResult.error(msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        } else {
            valueOperations.getOperations().delete(SysConstant.PHONE_RESET_TRANS_CODE_PREFIX + phone);
        }
        Member member = memberService.findOne(user.getId());
        member.setJyPassword(Md5.md5Digest(newPassword + member.getSalt()).toLowerCase());
        return MessageResult.success(msService.getMessage("SETTING_JY_PASSWORD"));
    }

    /**
     * Daftarkan nomor seluler
     *
     * @param password
     * @param phone
     * @param code
     * @param user
     * @return
     */
    @RequestMapping("/bind/phone")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult bindPhone(HttpServletRequest request, String password, String phone, String code, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(password, msService.getMessage("MISSING_LOGIN_PASSWORD"));
        hasText(phone, msService.getMessage("MISSING_PHONE"));
        hasText(code, msService.getMessage("MISSING_VERIFICATION_CODE"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        Object cache = valueOperations.get(SysConstant.PHONE_BIND_CODE_PREFIX + phone);
        notNull(cache, msService.getMessage("NO_GET_VERIFICATION_CODE"));
        Member member1 = memberService.findByPhone(phone);
        isTrue(member1 == null, msService.getMessage("PHONE_ALREADY_BOUND"));
        if (!code.equals(cache.toString())) {
            return MessageResult.error(msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        } else {
            valueOperations.getOperations().delete(SysConstant.PHONE_BIND_CODE_PREFIX + phone);
        }
        Member member = memberService.findOne(user.getId());
        isTrue(member.getMobilePhone() == null, msService.getMessage("REPEAT_PHONE_REQUEST"));
        if (member.getPassword().equals(Md5.md5Digest(password + member.getSalt()).toLowerCase())) {
            member.setMobilePhone(phone);
            return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
        } else {
            request.removeAttribute(SysConstant.SESSION_MEMBER);
            return MessageResult.error(msService.getMessage("PASSWORD_ERROR"));
        }
    }


    /**
     *
     * Ubah kata sandi masuk
     *
     * @param request
     * @param oldPassword
     * @param newPassword
     * @param code
     * @param user
     * @return
     * @throws Exception
     */
    @RequestMapping("/update/password")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult updateLoginPassword(HttpServletRequest request, String oldPassword, String newPassword, String code, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(oldPassword, msService.getMessage("MISSING_OLD_PASSWORD"));
        hasText(newPassword, msService.getMessage("MISSING_NEW_PASSWORD"));
        isTrue(newPassword.length() >= 6 && newPassword.length() <= 20, msService.getMessage("PASSWORD_LENGTH_ILLEGAL"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        String mobilePhone = user.getMobilePhone();
        if(!StringUtils.isEmpty(user.getEmail())){
            mobilePhone = user.getEmail();
        }
        Object cache = valueOperations.get(SysConstant.PHONE_UPDATE_PASSWORD_PREFIX + mobilePhone);
        notNull(cache, msService.getMessage("NO_GET_VERIFICATION_CODE"));
        hasText(code, msService.getMessage("MISSING_VERIFICATION_CODE"));
        if (!code.equals(cache.toString())) {
            return MessageResult.error(msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        } else {
            valueOperations.getOperations().delete(SysConstant.PHONE_UPDATE_PASSWORD_PREFIX + mobilePhone);
        }
        Member member = memberService.findOne(user.getId());
        request.removeAttribute(SysConstant.SESSION_MEMBER);
        isTrue(Md5.md5Digest(oldPassword + member.getSalt()).toLowerCase().equals(member.getPassword()), msService.getMessage("PASSWORD_ERROR"));
        member.setPassword(Md5.md5Digest(newPassword + member.getSalt()).toLowerCase());
        return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
    }

    /**
     * Daftarkan email
     *
     * @param request
     * @param password
     * @param code
     * @param email
     * @param user
     * @return
     */
    @RequestMapping("/bind/email")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult bindEmail(HttpServletRequest request, String password, String code, String email, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        hasText(password, msService.getMessage("MISSING_LOGIN_PASSWORD"));
        hasText(code, msService.getMessage("MISSING_VERIFICATION_CODE"));
        hasText(email, msService.getMessage("MISSING_EMAIL"));
        isTrue(ValidateUtil.isEmail(email), msService.getMessage("EMAIL_FORMAT_ERROR"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        Object cache = valueOperations.get(SysConstant.EMAIL_BIND_CODE_PREFIX + email);
        notNull(cache, msService.getMessage("NO_GET_VERIFICATION_CODE"));
        isTrue(code.equals(cache.toString()), msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        Member member = memberService.findOne(user.getId());
        isTrue(member.getEmail() == null, msService.getMessage("REPEAT_EMAIL_REQUEST"));
        if (!Md5.md5Digest(password + member.getSalt()).toLowerCase().equals(member.getPassword())) {
            request.removeAttribute(SysConstant.SESSION_MEMBER);
            return MessageResult.error(msService.getMessage("PASSWORD_ERROR"));
        } else {
            member.setEmail(email);
            return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
        }
    }

    /**
     * Verifikasi identitas
     *
     * @param realName
     * @param idCard
     * @param user
     * @return
     */
    @RequestMapping("/real/name")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult realApprove(String realName, String idCard, String idCardFront,
                                     String idCardBack, String handHeldIdCard,
                                     @SessionAttribute(SESSION_MEMBER) AuthMember user) {
        hasText(realName, msService.getMessage("MISSING_REAL_NAME"));
        hasText(idCard, msService.getMessage("MISSING_ID_CARD"));
        hasText(idCardFront, msService.getMessage("MISSING_ID_CARD_FRONT"));
        hasText(idCardBack, msService.getMessage("MISSING_ID_CARD_BACK"));
        hasText(handHeldIdCard, msService.getMessage("MISSING_ID_CARD_HAND"));
        Member member = memberService.findOne(user.getId());
//        if ("China".equals(member.getCountry().getEnName())) {
//            isTrue(ValidateUtil.isChineseName(realName), msService.getMessage("REAL_NAME_ILLEGAL"));
//            isTrue(IdcardValidator.isValidate18Idcard(idCard), msService.getMessage("ID_CARD_ILLEGAL"));
//        }
        isTrue(member.getRealNameStatus() == RealNameStatus.NOT_CERTIFIED, msService.getMessage("REPEAT_REAL_NAME_REQUEST"));
        int count = memberApplicationService.queryByIdCard(idCard);
        if(count>0){
            return MessageResult.error(msService.getMessage("ONLY_AUTHENTICATE_ONCE"));
        }
        MemberApplication memberApplication = new MemberApplication();
        memberApplication.setAuditStatus(AuditStatus.AUDIT_ING);
        memberApplication.setRealName(realName);
        memberApplication.setIdCard(idCard);
        memberApplication.setMember(member);
        memberApplication.setIdentityCardImgFront(idCardFront);
        memberApplication.setIdentityCardImgInHand(handHeldIdCard);
        memberApplication.setIdentityCardImgReverse(idCardBack);
        memberApplication.setCreateTime(new Date());
        memberApplicationService.save(memberApplication);
        member.setRealNameStatus(RealNameStatus.AUDITING);
        return MessageResult.success(msService.getMessage("REAL_APPLY_SUCCESS"));
    }


    /**
     * Status verifikasi identitas
     *
     * @param user
     * @return
     */
    @PostMapping("/real/detail")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult realNameApproveDetail(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        Member member = memberService.findOne(user.getId());
        List<Predicate> predicateList = new ArrayList<>();
        predicateList.add(QMemberApplication.memberApplication.member.eq(member));
        PageResult<MemberApplication> memberApplicationPageResult = memberApplicationService.query(predicateList, null, null);
        MemberApplication memberApplication = new MemberApplication();
        if (memberApplicationPageResult != null && memberApplicationPageResult.getContent() != null
                && memberApplicationPageResult.getContent().size() > 0) {
            memberApplication = memberApplicationPageResult.getContent().get(0);
        }
        MessageResult result = MessageResult.success();
        result.setData(memberApplication);
        return result;
    }

    /** Baca metode pembayaran milik akun dalam sesi. */
    @RequestMapping("/account/setting")
    @Transactional(readOnly = true)
    public MessageResult accountSetting(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        Member member = memberService.findOne(user.getId());
        hasText(member.getIdNumber(), msService.getMessage("NO_REAL_NAME"));
        hasText(member.getJyPassword(), msService.getMessage("NO_JY_PASSWORD"));
        BankInfo bank = localPayments.bankDestination(member);
        MemberAccount memberAccount = MemberAccount.builder()
                .aliVerified(IS_FALSE)
                .wechatVerified(IS_FALSE)
                .bankInfo(bank)
                .bankVerified(bank == null ? IS_FALSE : IS_TRUE)
                .goPayEnabled(localPayments.isGoPayEnabled() ? Boolean.TRUE : null)
                .goPayPhone(localPayments.profilePhone(member))
                .realName(member.getRealName())
                .build();
        MessageResult result = MessageResult.success();
        result.setData(memberAccount);
        return result;
    }


    /** Daftarkan rekening bank Indonesia. */
    @PostMapping("/bind/bank")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult bindBank(@Valid BindBank bindBank, BindingResult bindingResult, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        isTrue(localPayments.bankDestination(member) == null, msService.getMessage("REPEAT_SETTING"));
        return doBank(bindBank, bindingResult, member);
    }

    private MessageResult doBank(BindBank bindBank, BindingResult bindingResult, Member member) throws Exception {
        MessageResult result = BindingResultUtil.validate(bindingResult);
        if (result != null) {
            return result;
        }
        checkPaymentCredentials(member, bindBank.getJyPassword());
        isTrue(member.getRealName().trim().equalsIgnoreCase(bindBank.getRealName().trim()), "Gunakan nama sesuai verifikasi identitas.");
        BankInfo bankInfo = new BankInfo();
        bankInfo.setBank(bindBank.getBank().trim());
        bankInfo.setBranch(bindBank.getBranch() == null ? null : bindBank.getBranch().trim());
        bankInfo.setCardNo(bindBank.getCardNo());
        isTrue(localPayments.isLocalBank(bankInfo), "Pilih bank Indonesia yang didukung dan nomor rekening yang valid.");
        member.setBankInfo(bankInfo);
        return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
    }

    /** Ubah rekening bank Indonesia. */
    @PostMapping("/update/bank")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult updateBank(@Valid BindBank bindBank, BindingResult bindingResult, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        return doBank(bindBank, bindingResult, memberService.findOne(user.getId()));
    }

    @RequestMapping({"/bind/ali", "/update/ali", "/bind/wechat", "/update/wechat"})
    public MessageResult retiredPayMethod(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        return MessageResult.error("Alipay dan WeChat Pay tidak lagi dapat didaftarkan. Gunakan metode pembayaran IDR.");
    }

    /** GoPay manual: gunakan nomor seluler akun, bukan tujuan dari metode lama. */
    @PostMapping("/update/gopay")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult updateGoPay(@SessionAttribute(SESSION_MEMBER) AuthMember user,
                                     @RequestParam("phone") String phone, @RequestParam("jyPassword") String jyPassword,
                                     @RequestParam("code") String code) throws Exception {
        if (!localPayments.isGoPayEnabled()) return MessageResult.error("GoPay belum diaktifkan.");
        Member member = memberService.findOne(user.getId());
        isTrue(LocalOtcPayments.verifiedRecipient(member), "Verifikasi identitas akun Indonesia diperlukan.");
        String normalized = LocalOtcPayments.normalizePhone(phone);
        isTrue(normalized != null && normalized.equals(LocalOtcPayments.normalizePhone(member.getMobilePhone())),
                "Gunakan nomor seluler Indonesia yang terdaftar pada akun.");
        isTrue(Integer.valueOf(1).equals(member.getGoogleState()) && StringUtils.hasText(member.getGoogleKey()),
                "Aktifkan autentikator sebelum mendaftarkan GoPay.");
        isTrue(code.matches("[0-9]{6}"), msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        String key = "otc:gopay:verify:" + user.getId();
        Long attempts = (Long) redisTemplate.execute(GOPAY_ATTEMPT, Collections.singletonList(key));
        isTrue(attempts != null && attempts <= 5, msService.getMessage("FREQUENTLY_REQUEST"));
        checkPaymentCredentials(member, jyPassword);
        long now = System.currentTimeMillis();
        isTrue(new GoogleAuthenticatorUtil().check_code(member.getGoogleKey(), Long.parseLong(code), now),
                msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        Long used = (Long) redisTemplate.execute(GOPAY_USE_TOTP, Collections.singletonList(key + ":used:" + now / 30000L));
        isTrue(Long.valueOf(1).equals(used), msService.getMessage("VERIFICATION_CODE_INCORRECT"));
        localPayments.saveProfile(member, normalized);
        return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
    }

    private void checkPaymentCredentials(Member member, String jyPassword) throws Exception {
        isTrue(LocalOtcPayments.verifiedRecipient(member), "Verifikasi identitas akun Indonesia diperlukan.");
        hasText(member.getJyPassword(), msService.getMessage("NO_JY_PASSWORD"));
        isTrue(StringUtils.hasText(jyPassword) && jyPassword.length() <= 20
                && Md5.md5Digest(jyPassword + member.getSalt()).toLowerCase().equals(member.getJyPassword()),
                msService.getMessage("ERROR_JYPASSWORD"));
    }

    /**
     * Status pengajuan verifikasi pedagang
     *
     * @param user
     * @return
     */
    @RequestMapping("/certified/business/status")
    public MessageResult certifiedBusinessStatus(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        Member member = memberService.findOne(user.getId());
        CertifiedBusinessInfo certifiedBusinessInfo = new CertifiedBusinessInfo();
        certifiedBusinessInfo.setCertifiedBusinessStatus(member.getCertifiedBusinessStatus());
        certifiedBusinessInfo.setEmail(member.getEmail());
        certifiedBusinessInfo.setMemberLevel(member.getMemberLevel());
        logger.info("Status anggota: {}",certifiedBusinessInfo);
        if(member.getCertifiedBusinessStatus().equals(CertifiedBusinessStatus.FAILED)){
            List<BusinessAuthApply> businessAuthApplyList=businessAuthApplyService.findByMemberAndCertifiedBusinessStatus(member,member.getCertifiedBusinessStatus());
            logger.info("Pengajuan verifikasi pedagang: {}",businessAuthApplyList);
            if(businessAuthApplyList!=null&&businessAuthApplyList.size()>0){
                certifiedBusinessInfo.setCertifiedBusinessStatus(businessAuthApplyList.get(0).getCertifiedBusinessStatus());
                logger.info("Pengajuan verifikasi pedagang terbaru: {}",businessAuthApplyList.get(0));
                certifiedBusinessInfo.setDetail(businessAuthApplyList.get(0).getDetail());
            }
        }

        List<BusinessCancelApply> businessCancelApplies = businessCancelApplyService.findByMember(member);
        if(businessCancelApplies!=null&&businessCancelApplies.size()>0){
            if(businessCancelApplies.get(0).getStatus()==RETURN_SUCCESS) {
                if(member.getCertifiedBusinessStatus()!=VERIFIED) {
                    certifiedBusinessInfo.setCertifiedBusinessStatus(RETURN_SUCCESS);
                }
            }else if(businessCancelApplies.get(0).getStatus()==RETURN_FAILED){
                certifiedBusinessInfo.setCertifiedBusinessStatus(RETURN_FAILED);
            }else{
                certifiedBusinessInfo.setCertifiedBusinessStatus(CANCEL_AUTH);
            }
        }


        MessageResult result = MessageResult.success();
        result.setData(certifiedBusinessInfo);
        return result;
    }

    /**
     * Ajukan verifikasi pedagang
     *
     * @param user
     * @return
     */
    @RequestMapping("/certified/business/apply")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult certifiedBusiness(@SessionAttribute(SESSION_MEMBER) AuthMember user, String json,
                                           @RequestParam Long businessAuthDepositId) {
        Member member = memberService.findOne(user.getId());
        //Hanya akun yang belum terverifikasi atau gagal verifikasi yang dapat mengajukan.
        isTrue(member.getCertifiedBusinessStatus().equals(CertifiedBusinessStatus.NOT_CERTIFIED)
                ||member.getCertifiedBusinessStatus().equals(CertifiedBusinessStatus.FAILED), msService.getMessage("REPEAT_APPLICATION"));
        isTrue(member.getMemberLevel().equals(MemberLevelEnum.REALNAME), msService.getMessage("NO_REAL_NAME"));
        //hasText(member.getEmail(), msService.getMessage("NOT_BIND_EMAIL"));
        List<BusinessAuthDeposit> depositList=businessAuthDepositService.findAllByStatus(CommonStatus.NORMAL);
        //Jika opsi jaminan tersedia, pilih salah satunya sebelum mengajukan verifikasi.
        BusinessAuthDeposit businessAuthDeposit=null;
        if(depositList!=null&&depositList.size()>0){
            if(businessAuthDepositId==null){
                return MessageResult.error("must select a kind of business auth deposit");
            }
            boolean flag=false;
            for(BusinessAuthDeposit deposit:depositList){
                if(deposit.getId().equals(businessAuthDepositId)){
                    businessAuthDeposit=deposit;
                    flag=true;
                }
            }
            if(!flag){
                return MessageResult.error("business auth deposit is not found");
            }
            MemberWallet memberWallet=memberWalletService.findByCoinUnitAndMemberId(businessAuthDeposit.getCoin().getUnit(),member.getId());
            if(memberWallet.getBalance().compareTo(businessAuthDeposit.getAmount())<0){
                return MessageResult.error("Saldo tidak mencukupi.");
            }
            //Bekukan jumlah dana jaminan.
            memberWallet.setBalance(memberWallet.getBalance().subtract(businessAuthDeposit.getAmount()));
            memberWallet.setFrozenBalance(memberWallet.getFrozenBalance().add(businessAuthDeposit.getAmount()));
        }
        //Catatan pengajuan.
        BusinessAuthApply businessAuthApply=new BusinessAuthApply();
        businessAuthApply.setCreateTime(new Date());
        businessAuthApply.setAuthInfo(json);
        businessAuthApply.setCertifiedBusinessStatus(CertifiedBusinessStatus.AUDITING);
        businessAuthApply.setMember(member);
        //Jaminan mungkin tidak diwajibkan.
        if(businessAuthDeposit!=null){
            businessAuthApply.setBusinessAuthDeposit(businessAuthDeposit);
            businessAuthApply.setAmount(businessAuthDeposit.getAmount());
        }
        businessAuthApplyService.create(businessAuthApply);

        member.setCertifiedBusinessApplyTime(new Date());
        member.setCertifiedBusinessStatus(CertifiedBusinessStatus.AUDITING);
        CertifiedBusinessInfo certifiedBusinessInfo = new CertifiedBusinessInfo();
        certifiedBusinessInfo.setCertifiedBusinessStatus(member.getCertifiedBusinessStatus());
        certifiedBusinessInfo.setEmail(member.getEmail());
        certifiedBusinessInfo.setMemberLevel(member.getMemberLevel());
        MessageResult result = MessageResult.success();
        result.setData(certifiedBusinessInfo);
        return result;
    }

    @RequestMapping("/business-auth-deposit/list")
    public MessageResult listBusinessAuthDepositList(){
        List<BusinessAuthDeposit> depositList=businessAuthDepositService.findAllByStatus(CommonStatus.NORMAL);
        depositList.forEach(deposit -> deposit.setAdminId(null));
        MessageResult result=MessageResult.success();
        result.setData(depositList);
        return result;
    }

    /**
     * Ubah nomor seluler saat nomor lama masih aktif
     *
     * @param request
     * @param password
     * @param phone
     * @param code
     * @param user
     * @return
     * @throws Exception
     */
    @RequestMapping("/change/phone")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult changePhone(HttpServletRequest request, String password, String phone, String code, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        hasText(password, msService.getMessage("MISSING_LOGIN_PASSWORD"));
        hasText(phone, msService.getMessage("MISSING_PHONE"));
        hasText(code, msService.getMessage("MISSING_VERIFICATION_CODE"));
        Member member1 = memberService.findByPhone(phone);
        isTrue(member1 == null, msService.getMessage("PHONE_ALREADY_BOUND"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        Object cache = valueOperations.get(SysConstant.PHONE_CHANGE_CODE_PREFIX + member.getMobilePhone());
        notNull(cache, msService.getMessage("NO_GET_VERIFICATION_CODE"));
        if ("86".equals(member.getCountry().getAreaCode())) {
            if (!ValidateUtil.isMobilePhone(phone.trim())) {
                return MessageResult.error(msService.getMessage("PHONE_FORMAT_ERROR"));
            }
        }
        if (member.getPassword().equals(Md5.md5Digest(password + member.getSalt()).toLowerCase())) {
            if (!code.equals(cache.toString())) {
                return MessageResult.error(msService.getMessage("VERIFICATION_CODE_INCORRECT"));
            } else {
                valueOperations.getOperations().delete(SysConstant.PHONE_CHANGE_CODE_PREFIX + member.getMobilePhone());
            }
            member.setMobilePhone(phone);
            return MessageResult.success(msService.getMessage("SETTING_SUCCESS"));
        } else {
            request.removeAttribute(SysConstant.SESSION_MEMBER);
            return MessageResult.error(msService.getMessage("PASSWORD_ERROR"));
        }
    }

    /**
     * Ajukan pembatalan verifikasi pedagang
     * @return
     */
    @PostMapping("/cancel/business")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult cancelBusiness(@SessionAttribute(SESSION_MEMBER) AuthMember user,
                                        @RequestParam(value = "detail",defaultValue = "")String detail) {
        log.info("user:{}",user);
        Member member=memberService.findOne(user.getId());
        if(member.getCertifiedBusinessStatus()==CANCEL_AUTH){
            return MessageResult.error("Pengembalian jaminan sedang ditinjau. Jangan kirim ulang.");
        }
        if(!member.getCertifiedBusinessStatus().equals(CertifiedBusinessStatus.VERIFIED)/*&&
                !member.getCertifiedBusinessStatus().equals(CertifiedBusinessStatus.RETURN_FAILED)*/){
            return MessageResult.error("you are not verified business");
        }

        List<BusinessAuthApply> businessAuthApplyList=businessAuthApplyService.findByMemberAndCertifiedBusinessStatus(member,CertifiedBusinessStatus.VERIFIED);
        if(businessAuthApplyList==null||businessAuthApplyList.size()<1){
            return MessageResult.error("you are not verified business,business auth apply not exist......");
        }

        if(businessAuthApplyList.get(0).getCertifiedBusinessStatus()!=CertifiedBusinessStatus.VERIFIED){
            return MessageResult.error("data exception, state inconsistency(CertifiedBusinessStatus in BusinessAuthApply and Member)");
        }

        member.setCertifiedBusinessStatus(CANCEL_AUTH);
        log.info("Status anggota: {}",member.getCertifiedBusinessStatus());
        memberService.save(member);
        log.info("Status anggota: {}",member.getCertifiedBusinessStatus());

        BusinessCancelApply cancelApply = new BusinessCancelApply();
        cancelApply.setDepositRecordId(businessAuthApplyList.get(0).getDepositRecordId());
        cancelApply.setMember(businessAuthApplyList.get(0).getMember());
        cancelApply.setStatus(CANCEL_AUTH);
        cancelApply.setReason(detail);
        log.info("Status pengajuan pengembalian jaminan: {}",cancelApply.getStatus());
        businessCancelApplyService.save(cancelApply);
        log.info("Status pengajuan pengembalian jaminan: {}",cancelApply.getStatus());

        return MessageResult.success();
    }

}

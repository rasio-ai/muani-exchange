package com.rasio.account.controller;

import com.rasio.otc.infra.LocalOtcPayments;
import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.GeneratorUtil;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.util.ValidateUtil;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;

import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.entity.Country;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.CountryService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;

import com.rasio.shared.vendor.provider.SMSProvider;

import javax.annotation.Resource;
import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;

import static com.rasio.shared.constant.SysConstant.ADD_ADDRESS_CODE_PREFIX;
import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static com.rasio.shared.util.MessageResult.error;
import static com.rasio.shared.util.MessageResult.success;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 08 Januari 2020
 */
@Slf4j
@RestController
@RequestMapping("/mobile")
public class SmsController {
    private static final SecureRandom CTC_RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> CTC_COOLDOWN = ctcCooldown();

    private static DefaultRedisScript<Long> ctcCooldown() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText("if redis.call('SET', KEYS[1], '1', 'NX', 'EX', 60) then return 1 else return 0 end");
        script.setResultType(Long.class);
        return script;
    }

    @Value("${rasio.ctc.idr.enabled:false}")
    private boolean ctcIdrEnabled;

    @Value("${spring.mail.username}")
    private String from;
    @Value("${spark.system.host}")
    private String host;
    @Value("${spark.system.name}")
    private String company;

    @Autowired
    private SMSProvider smsProvider;
    @Autowired
    private RedisTemplate redisTemplate;
    @Autowired
    private MemberService memberService;
    @Resource
    private LocaleMessageSourceService localeMessageSourceService;
    @Autowired
    private CountryService countryService;

    @Autowired
    private JavaMailSender javaMailSender;
    /**
     * Kirim kode verifikasi pendaftaran
     *
     * @return
     */
    @PostMapping("/code")
    public MessageResult sendCheckCode(String phone, String country) throws Exception {
        Assert.isTrue(!memberService.phoneIsExist(phone), localeMessageSourceService.getMessage("PHONE_ALREADY_EXISTS"));
        Assert.notNull(country, localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        Country country1 = countryService.findOne(country);
        Assert.notNull(country1, localeMessageSourceService.getMessage("REQUEST_ILLEGAL"));
        ValueOperations valueOperations = redisTemplate.opsForValue();
        String key = SysConstant.PHONE_REG_CODE_PREFIX + phone;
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

    /**
     * Kode verifikasi untuk mengatur ulang kata sandi transaksi
     *
     * @param user
     * @return
     */
    @RequestMapping(value = "/transaction/code", method = RequestMethod.POST)
    public MessageResult sendResetTransactionCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        //Periksa apakah nomor ponsel atau alamat email yang tertaut
        String email = member.getEmail();
        String mobile = member.getMobilePhone();
        ValueOperations valueOperations = redisTemplate.opsForValue();
        if(!StringUtils.isEmpty(email)){
            //Kirim kode verifikasi melalui email
            sentEmailAddCode(valueOperations, email, randomCode,SysConstant.PHONE_RESET_TRANS_CODE_PREFIX);
        }else if(!StringUtils.isEmpty(mobile)){
            MessageResult result;
            if ("86".equals(member.getCountry().getAreaCode())) {
                result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
            } else {
                result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
            }
            if (result.getCode() == 0) {
                String key = SysConstant.PHONE_RESET_TRANS_CODE_PREFIX + member.getMobilePhone();
                valueOperations.getOperations().delete(key);
                // Simpan kode verifikasi dalam cache
                valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            } else {
                return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
            }
        }else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
        return success(localeMessageSourceService.getMessage("SENT_SUCCESS_TEN"));
    }

    /**
     * Kode verifikasi untuk menautkan nomor ponsel
     *
     * @param phone
     * @return
     * @throws Exception
     */
    @RequestMapping(value = "/bind/code", method = RequestMethod.POST)
    public MessageResult setBindPhoneCode(String country, String phone, @SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        Assert.isNull(member.getMobilePhone(), localeMessageSourceService.getMessage("REPEAT_PHONE_REQUEST"));
        MessageResult result;
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));

        // Ubah negara tempat tinggal
        if (StringUtils.isNotBlank(country)) {
            Country one = countryService.findOne(country);
            if (one != null) {
                member.setCountry(one);
                memberService.saveAndFlush(member);
            }
        }


        if ("86".equals(member.getCountry().getAreaCode())) {
//            if (!ValidateUtil.isMobilePhone(phone.trim())) {
//                return error(localeMessageSourceService.getMessage("PHONE_EMPTY_OR_INCORRECT"));
//            }
            result = smsProvider.sendVerifyMessage(phone, randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + phone);
        }
        if (result.getCode() == 0) {
            ValueOperations valueOperations = redisTemplate.opsForValue();
            String key = SysConstant.PHONE_BIND_CODE_PREFIX + phone;
            valueOperations.getOperations().delete(key);
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }

    /**
     * Kode verifikasi untuk mengubah kata sandi login
     *
     * @param user
     * @return
     */
    @RequestMapping(value = "/update/password/code", method = RequestMethod.POST)
    public MessageResult updatePasswordCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
//        Assert.hasText(member.getMobilePhone(), localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        ValueOperations valueOperations = redisTemplate.opsForValue();

        //Periksa apakah nomor ponsel atau alamat email yang tertaut
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        String email = member.getEmail();
        String mobile = member.getMobilePhone();
        if(!StringUtils.isEmpty(email)){
            //Kirim kode verifikasi melalui email
            String key = SysConstant.PHONE_UPDATE_PASSWORD_PREFIX + email;
            Object code = valueOperations.get(key);
            if (code != null) {
                //Tolak permintaan jika jarak antarpermintaan kurang dari satu menit
                if (!BigDecimalUtils.compare(DateUtil.diffMinute((Date) (valueOperations.get(key + "Time"))), BigDecimal.ONE)) {
                    return error(localeMessageSourceService.getMessage("FREQUENTLY_REQUEST"));
                }
            }
            sentEmailAddCode(valueOperations, email, randomCode,SysConstant.PHONE_UPDATE_PASSWORD_PREFIX);

        }else if(!StringUtils.isEmpty(mobile)) {

            String key = SysConstant.PHONE_UPDATE_PASSWORD_PREFIX + mobile;
            Object code = valueOperations.get(key);
            if (code != null) {
                //Tolak permintaan jika jarak antarpermintaan kurang dari satu menit
                if (!BigDecimalUtils.compare(DateUtil.diffMinute((Date) (valueOperations.get(key + "Time"))), BigDecimal.ONE)) {
                    return error(localeMessageSourceService.getMessage("FREQUENTLY_REQUEST"));
                }
            }
            MessageResult result;

            if ("86".equals(member.getCountry().getAreaCode())) {
                result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
            } else {
                result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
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
        }else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
        return success(localeMessageSourceService.getMessage("SENT_SUCCESS_TEN"));

    }

    @RequestMapping(value = "/add/address/code", method = RequestMethod.POST)
    public MessageResult addAddressCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        Assert.hasText(member.getMobilePhone(), localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        MessageResult result;
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        if ("86".equals(member.getCountry().getAreaCode())) {
            result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
        }
        if (result.getCode() == 0) {
            ValueOperations valueOperations = redisTemplate.opsForValue();
            String key = SysConstant.PHONE_ADD_ADDRESS_PREFIX + member.getMobilePhone();
            valueOperations.getOperations().delete(key);
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }

    @RequestMapping(value = "/activity/code", method = RequestMethod.POST)
    public MessageResult attendActivityCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
//        Assert.hasText(member.getMobilePhone(), localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        MessageResult result;
        //Periksa apakah nomor ponsel atau alamat email yang tertaut
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        String email = member.getEmail();
        String mobile = member.getMobilePhone();
        ValueOperations valueOperations = redisTemplate.opsForValue();
        if(!StringUtils.isEmpty(email)){
            //Kirim kode verifikasi melalui email
            String key = SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + email;
            Object code = valueOperations.get(key);
            if (code != null) {
                //Tolak permintaan jika jarak antarpermintaan kurang dari satu menit
                if (!BigDecimalUtils.compare(DateUtil.diffMinute((Date) (valueOperations.get(key + "Time"))), BigDecimal.ONE)) {
                    return error(localeMessageSourceService.getMessage("FREQUENTLY_REQUEST"));
                }
            }
            sentEmailAddCode(valueOperations, email, randomCode,SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX);

        }else if(!StringUtils.isEmpty(mobile)) {

            if ("86".equals(member.getCountry().getAreaCode())) {
                result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
            } else {
                result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
            }
            if (result.getCode() == 0) {
                String key = SysConstant.PHONE_ATTEND_ACTIVITY_PREFIX + member.getMobilePhone();
                valueOperations.getOperations().delete(key);
                // Simpan kode verifikasi dalam cache
                valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
                return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
            } else {
                return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
            }
        }else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
        return success(localeMessageSourceService.getMessage("SENT_SUCCESS_TEN"));

    }

    @RequestMapping(value = "/withdraw/code", method = RequestMethod.POST)
    public MessageResult withdrawCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        //Periksa apakah nomor ponsel atau alamat email yang tertaut
        String email = member.getEmail();
        String mobile = member.getMobilePhone();
        ValueOperations valueOperations = redisTemplate.opsForValue();
        if(!StringUtils.isEmpty(email)){
            //Kirim kode verifikasi melalui email
            sentEmailAddCode(valueOperations, email, randomCode,SysConstant.PHONE_WITHDRAW_MONEY_CODE_PREFIX);
        }else if(!StringUtils.isEmpty(mobile)){
            //Kirim kode verifikasi ke nomor ponsel
            MessageResult result;
            log.info("===Pengiriman kode verifikasi penarikan aset===mobile："+member.getMobilePhone());
            if ("86".equals(member.getCountry().getAreaCode())) {
                result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
            } else {
                result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
            }
            if (result.getCode() == 0) {
                String key = SysConstant.PHONE_WITHDRAW_MONEY_CODE_PREFIX + member.getMobilePhone();
                valueOperations.getOperations().delete(key);
                // Simpan kode verifikasi dalam cache
                valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            } else {
                return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
            }
        }else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
        return success(localeMessageSourceService.getMessage("SENT_SUCCESS_TEN"));
    }

    @Async
    public void sentEmailAddCode(ValueOperations valueOperations, String email, String code,String key) throws MessagingException, IOException, TemplateException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = null;
        helper = new MimeMessageHelper(mimeMessage, true);
        helper.setFrom(from);
        helper.setTo(email);
        helper.setSubject(company);
        Map<String, Object> model = new HashMap<>(16);
        model.put("code", code);
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_26);
        cfg.setClassForTemplateLoading(this.getClass(), "/templates");
        Template template = cfg.getTemplate("addAddressCodeEmail.ftl");
        String html = FreeMarkerTemplateUtils.processTemplateIntoString(template, model);
        helper.setText(html, true);
        //Kirim email
        javaMailSender.send(mimeMessage);
        valueOperations.set(key + email, code, 10, TimeUnit.MINUTES);
        valueOperations.set(key + email + "Time", new Date(), 10, TimeUnit.MINUTES);
    }

    @RequestMapping(value = "/ctc/code", method = RequestMethod.POST)
    public MessageResult ctcCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        if (!ctcIdrEnabled) return error("Pembuatan pesanan CTC IDR belum aktif.");
        Member member = memberService.findOne(user.getId());
        if (!LocalOtcPayments.verifiedRecipient(member)) return error("Verifikasi identitas akun Indonesia diperlukan.");
        String mobile = LocalOtcPayments.normalizePhone(member.getMobilePhone());
        if (mobile == null) return error(localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        String cooldown = "ctc:sms:wait:" + user.getId();
        if (!Long.valueOf(1L).equals(redisTemplate.execute(CTC_COOLDOWN, Collections.singletonList(cooldown)))) {
            return error(localeMessageSourceService.getMessage("FREQUENTLY_REQUEST"));
        }
        String code = String.valueOf(100000 + CTC_RANDOM.nextInt(900000));
        MessageResult result;
        try {
            result = smsProvider.sendInternationalMessage(code, "62" + mobile.substring(1));
        } catch (Exception e) {
            return error(localeMessageSourceService.getMessage("SEND_FAILED"));
        }
        if (result == null || result.getCode() != 0) return error(localeMessageSourceService.getMessage("SEND_FAILED"));
        String key = SysConstant.PHONE_CTC_TRADE_CODE_PREFIX + member.getMobilePhone();
        redisTemplate.delete(key + ":attempts");
        redisTemplate.opsForValue().set(key, code, 10, TimeUnit.MINUTES);
        return success(localeMessageSourceService.getMessage("SENT_SUCCESS_TEN"));
    }

    /**
     * Kode verifikasi untuk kata sandi yang lupa
     */
    @RequestMapping(value = "/reset/code", method = RequestMethod.POST)
    public MessageResult resetPasswordCode(String account) throws Exception {
        Member member = memberService.findByPhone(account);
        Assert.notNull(member, localeMessageSourceService.getMessage("MEMBER_NOT_EXISTS"));
        MessageResult result;
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        if ("86".equals(member.getCountry().getAreaCode())) {
            result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
        }
        if (result.getCode() == 0) {
            ValueOperations valueOperations = redisTemplate.opsForValue();
            String key = SysConstant.RESET_PASSWORD_CODE_PREFIX + member.getMobilePhone();
            valueOperations.getOperations().delete(key);
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }

    /**
     * Kode verifikasi untuk mengganti nomor ponsel
     */
    @RequestMapping(value = "/change/code", method = RequestMethod.POST)
    public MessageResult resetPhoneCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        Assert.hasText(member.getMobilePhone(), localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        MessageResult result;
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        if ("86".equals(member.getCountry().getAreaCode())) {
            result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
        }
        if (result.getCode() == 0) {
            ValueOperations valueOperations = redisTemplate.opsForValue();
            String key = SysConstant.PHONE_CHANGE_CODE_PREFIX + member.getMobilePhone();
            valueOperations.getOperations().delete(key);
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }

    /**
     * Kirim kode verifikasi untuk menautkan API
     * @param user
     * @return
     * @throws Exception
     */
    @RequestMapping(value = "api/code", method = RequestMethod.POST)
    public MessageResult bindApiSendCode(@SessionAttribute(SESSION_MEMBER) AuthMember user) throws Exception {
        Member member = memberService.findOne(user.getId());
        Assert.hasText(member.getMobilePhone(), localeMessageSourceService.getMessage("NOT_BIND_PHONE"));
        MessageResult result;
        log.info("===Pengiriman kode verifikasi kunci API===mobile："+member.getMobilePhone());
        String randomCode = String.valueOf(GeneratorUtil.getRandomNumber(100000, 999999));
        if ("86".equals(member.getCountry().getAreaCode())) {
            result = smsProvider.sendVerifyMessage(member.getMobilePhone(), randomCode);
        } else {
            result = smsProvider.sendInternationalMessage(randomCode, member.getCountry().getAreaCode() + member.getMobilePhone());
        }
        if (result.getCode() == 0) {
            ValueOperations valueOperations = redisTemplate.opsForValue();
            String key = SysConstant.API_BIND_CODE_PREFIX + member.getMobilePhone();
            valueOperations.getOperations().delete(key);
            // Simpan kode verifikasi dalam cache
            valueOperations.set(key, randomCode, 10, TimeUnit.MINUTES);
            return success(localeMessageSourceService.getMessage("SEND_SMS_SUCCESS"));
        } else {
            return error(localeMessageSourceService.getMessage("SEND_SMS_FAILED"));
        }
    }
}

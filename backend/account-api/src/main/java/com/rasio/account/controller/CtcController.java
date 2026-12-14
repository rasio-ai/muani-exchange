package com.rasio.account.controller;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static org.springframework.util.Assert.isTrue;
import static org.springframework.util.StringUtils.hasText;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationAdapter;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.rasio.otc.infra.LocalOtcPayments;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.controller.BaseController;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.CtcAcceptor;
import com.rasio.shared.entity.CtcOrder;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.CtcAcceptorService;
import com.rasio.shared.service.CtcOrderService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.GeneratorUtil;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.vendor.provider.SMSProvider;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;

@RestController
@RequestMapping("ctc")
public class CtcController extends BaseController {
    private static final Logger LOG = LoggerFactory.getLogger(CtcController.class);
    private static final String RATE_URL = "http://bitrade-market/market/exchange-rate/ctc-usdt-idr";
    private static final BigDecimal SELL_SPREAD = new BigDecimal("0.011");
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("50");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("50000");
    private static final DefaultRedisScript<Long> CONSUME_OTP = new DefaultRedisScript<>();

    static {
        CONSUME_OTP.setScriptText("if redis.call('GET',KEYS[1]) == ARGV[1] then "
                + "redis.call('DEL',KEYS[1],KEYS[1]..':attempts'); return 1 end; "
                + "if redis.call('EXISTS',KEYS[1])==0 then return 0 end; "
                + "local key=KEYS[1]..':attempts'; local n=redis.call('INCR',key); "
                + "if n==1 then redis.call('EXPIRE',key,600) end; "
                + "if n>=5 then redis.call('DEL',KEYS[1],key) end; return 0");
        CONSUME_OTP.setResultType(Long.class);
    }

    @Autowired
    private CtcOrderService ctcOrderService;
    @Autowired
    private CtcAcceptorService ctcAcceptorService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private MemberWalletService memberWalletService;
    @Autowired
    private RedisTemplate<String, String> redisTemplate;
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private SMSProvider smsProvider;
    @Autowired
    private JavaMailSender javaMailSender;

    @Value("${rasio.ctc.idr.enabled:false}")
    private boolean idrEnabled;
    @Value("${rasio.payment.idr.bank-names:}")
    private String idrBankNames = "";
    @Value("${spring.mail.username}")
    private String from;
    @Value("${spark.system.name}")
    private String company;
    @Value("${spark.system.admins}")
    private String admins;
    @Value("${spark.system.admin-phones}")
    private String adminPhones;

    @RequestMapping("page-query")
    public MessageResult list(@SessionAttribute(SESSION_MEMBER) AuthMember user, int pageNo, int pageSize) {
        if (pageNo < 1 || pageSize < 1 || pageSize > 100) return error("Parameter halaman tidak valid.");
        Member member = memberService.findOne(user.getId());
        if (member == null) return error("Pengguna tidak ditemukan.");
        Page<CtcOrder> orders = ctcOrderService.queryByMember(member, pageNo, pageSize);
        return success(orders);
    }

    @RequestMapping("detail")
    public MessageResult detailOrder(@SessionAttribute(SESSION_MEMBER) AuthMember user, Long oid) {
        if (oid == null || oid <= 0) return error("Nomor pesanan tidak valid.");
        Member member = memberService.findOne(user.getId());
        if (member == null) return error("Pengguna tidak ditemukan.");
        CtcOrder order = ctcOrderService.findById(oid);
        if (order == null) return error("Pesanan tidak ditemukan.");
        if (!ownsOrder(member, order)) return error("Pesanan bukan milik Anda.");
        order.setCurrentTime(DateUtil.getCurrentDate());
        return success(order);
    }

    @PostMapping("new-ctc-order")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult add(@SessionAttribute(SESSION_MEMBER) AuthMember user,
                             BigDecimal price, BigDecimal amount, String payType, Integer direction,
                             String unit, String fundpwd, @RequestParam("code") String code,
                             @RequestParam(value = "fiatCurrency", required = false) String fiatCurrency) throws Exception {
        if (!idrEnabled) return error("Pembuatan pesanan CTC IDR belum aktif.");
        if (!CtcOrder.FIAT_IDR.equals(fiatCurrency) || !"bank".equals(payType)) {
            return error("Pesanan CTC baru hanya menerima transfer bank dalam rupiah (IDR).");
        }
        if (!"USDT".equals(unit) || direction == null || (direction != 0 && direction != 1)) {
            return error("Pilih transaksi beli atau jual USDT.");
        }
        if (price == null || price.signum() <= 0 || price.scale() < -16 || price.scale() > 32 || price.precision() > 32) {
            return error("Harga transaksi tidak valid.");
        }
        if (amount == null || amount.scale() < -16 || amount.scale() > 32 || amount.precision() > 32
                || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0
                || amount.stripTrailingZeros().scale() > 2) {
            return error("Jumlah harus antara 50 dan 50.000 USDT, dengan paling banyak dua angka desimal.");
        }
        if (!hasText(fundpwd) || fundpwd.length() > 128 || code == null || !code.matches("[0-9]{6}")) {
            return error("Masukkan kata sandi dana dan kode SMS yang valid.");
        }

        Member member = memberService.findOne(user.getId());
        if (member == null) return error("Pengguna tidak ditemukan.");
        if (member.getMemberLevel() == null || member.getMemberLevel() == MemberLevelEnum.GENERAL
                || !LocalOtcPayments.verifiedRecipient(member)) {
            return error("Selesaikan verifikasi identitas terlebih dahulu.");
        }
        if (member.getTransactionStatus() != BooleanEnum.IS_TRUE) return error("Akun Anda tidak dapat bertransaksi.");
        if (!hasText(member.getJyPassword())) return error("Atur kata sandi dana terlebih dahulu.");
        if (!Md5.md5Digest(fundpwd + member.getSalt()).toLowerCase(Locale.ROOT).equals(member.getJyPassword())) {
            return error("Kata sandi dana salah.");
        }
        if (!hasText(member.getMobilePhone())) return error("Tautkan nomor ponsel terlebih dahulu.");

        boolean sell = direction == 1;
        MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(unit, user.getId());
        if (wallet == null) return error("Dompet USDT tidak ditemukan.");
        if (sell && (wallet.getBalance() == null || wallet.getBalance().compareTo(amount) < 0)) {
            return error("Saldo USDT tidak mencukupi.");
        }
        if (ctcOrderService.hasTooManyPendingOrders()) {
            return error("Tunggu hingga pesanan yang sedang diproses selesai.");
        }

        if (sell && !isIdrBankDestination(member.getBankInfo())) {
            return error("Lengkapi rekening bank Indonesia atas nama Anda.");
        }
        Member acceptor = ctcAcceptorService.findByStatus(1).stream().map(CtcAcceptor::getMember)
                .filter(candidate -> candidate != null && !Objects.equals(candidate.getId(), member.getId())
                        && LocalOtcPayments.verifiedRecipient(candidate) && (sell || isIdrBankDestination(candidate.getBankInfo())))
                .findFirst().orElse(null);
        if (acceptor == null) return error("Mitra CTC dengan rekening tujuan yang sesuai tidak tersedia.");
        Member recipient = sell ? member : acceptor;
        BankInfo bank = recipient.getBankInfo();

        BigDecimal quote = executionPrice(sell);
        if (quote == null) return error("Kurs CTC IDR belum tersedia. Coba lagi nanti.");
        if (price.compareTo(quote) != 0) return error("Harga CTC berubah. Muat ulang harga sebelum memesan.");
        BigDecimal money = amount.multiply(quote).setScale(0, RoundingMode.DOWN);
        if (money.signum() <= 0 || money.precision() > 16) return error("Nominal transfer IDR tidak valid.");

        String otpKey = SysConstant.PHONE_CTC_TRADE_CODE_PREFIX + member.getMobilePhone();
        Long consumed;
        try {
            consumed = redisTemplate.execute(CONSUME_OTP, Collections.singletonList(otpKey), code);
        } catch (DataAccessException e) {
            return error("Verifikasi SMS belum tersedia. Coba lagi dengan kode baru bila diperlukan.");
        }
        if (!Long.valueOf(1L).equals(consumed)) return error("Kode SMS salah, kedaluwarsa, atau sudah digunakan.");

        if (sell) {
            isTrue(ctcOrderService.freezeSale(wallet.getId(), amount), "Saldo USDT tidak dapat dibekukan.");
        }
        CtcOrder order = new CtcOrder();
        order.setOrderSn(GeneratorUtil.getOrderId("C2C"));
        order.setMember(member);
        order.setAcceptor(acceptor);
        order.setPrice(quote);
        order.setAmount(amount);
        order.setMoney(money);
        order.setDirection(direction);
        order.setUnit(unit);
        order.setPayMode(payType);
        order.setFiatCurrency(CtcOrder.FIAT_IDR);
        BankInfo bankSnapshot = new BankInfo();
        bankSnapshot.setBank(bank.getBank());
        bankSnapshot.setBranch(bank.getBranch());
        bankSnapshot.setCardNo(bank.getCardNo());
        order.setBankInfo(bankSnapshot);
        order.setRealName(recipient.getRealName());
        Date now = DateUtil.getCurrentDate();
        order.setCreateTime(now);
        if (!sell) {
            order.setStatus(1);
            order.setConfirmTime(now);
        }

        CtcOrder saved = ctcOrderService.saveAndFlush(order);
        isTrue(saved != null && saved.getId() != null && saved.getId() > 0, "Pesanan CTC tidak dapat disimpan.");
        saved.setCurrentTime(now);
        return success(saved);
    }

    private static boolean ownsOrder(Member member, CtcOrder order) {
        return order.getMember() != null && member.getId().equals(order.getMember().getId());
    }

    private boolean isIdrBankDestination(BankInfo bank) {
        if (bank == null || !hasText(bank.getBank()) || bank.getCardNo() == null
                || !bank.getCardNo().matches("[0-9]{8,19}") || bank.getCardNo().matches("0+")) {
            return false;
        }
        // ponytail: daftar bank operasional; verifikasi kepemilikan rekening tetap manual.
        for (String name : idrBankNames.split(",")) {
            if (bank.getBank().trim().equalsIgnoreCase(name.trim())) return true;
        }
        return false;
    }

    private BigDecimal executionPrice(boolean sell) {
        try {
            ResponseEntity<MessageResult> response = restTemplate.getForEntity(RATE_URL, MessageResult.class);
            MessageResult result = response.getBody();
            if (response.getStatusCode().value() != 200 || result == null || result.getCode() != 0
                    || !(result.getData() instanceof String)) return null;
            String raw = (String) result.getData();
            if (raw.length() > 32 || !raw.matches("[0-9]+(\\.[0-9]+)?")) return null;
            BigDecimal buy = new BigDecimal(raw);
            BigDecimal price = (sell ? buy.subtract(buy.multiply(SELL_SPREAD).setScale(2, RoundingMode.DOWN)) : buy)
                    .setScale(2, RoundingMode.DOWN);
            return price.signum() > 0 && price.precision() <= 18 ? price : null;
        } catch (RestClientException | IllegalStateException e) {
            // RestTemplate/Ribbon: kegagalan HTTP, pemetaan respons, atau tidak ada instans pasar.
            return null;
        }
    }

    @PostMapping("cancel-ctc-order")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult cancelOrder(@SessionAttribute(SESSION_MEMBER) AuthMember user, Long oid) {
        if (oid == null || oid <= 0) return error("Nomor pesanan tidak valid.");
        Member member = memberService.findOne(user.getId());
        if (member == null) return error("Pengguna tidak ditemukan.");
        CtcOrder order = ctcOrderService.findForUpdate(oid);
        if (order == null) return error("Pesanan tidak ditemukan.");
        if (!ownsOrder(member, order)) return error("Pesanan bukan milik Anda.");
        if (order.getStatus() != 0 && !(order.getDirection() == 0 && order.getStatus() == 1)) {
            return error("Pesanan sedang diproses dan tidak dapat dibatalkan.");
        }
        if (order.getDirection() == 1) {
            MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(order.getUnit(), member.getId());
            if (wallet == null || !ctcOrderService.thawSale(wallet.getId(), order.getAmount())) {
                return error("Saldo beku tidak dapat dikembalikan.");
            }
        }
        order.setStatus(4);
        order.setCancelReason("Dibatalkan oleh pengguna.");
        order.setCancelTime(DateUtil.getCurrentDate());
        CtcOrder saved = ctcOrderService.saveAndFlush(order);
        saved.setCurrentTime(DateUtil.getCurrentDate());
        return success(saved);
    }

    @PostMapping("pay-ctc-order")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult payOrder(@SessionAttribute(SESSION_MEMBER) AuthMember user, Long oid) {
        if (oid == null || oid <= 0) return error("Nomor pesanan tidak valid.");
        Member member = memberService.findOne(user.getId());
        if (member == null) return error("Pengguna tidak ditemukan.");
        CtcOrder order = ctcOrderService.findForUpdate(oid);
        if (order == null) return error("Pesanan tidak ditemukan.");
        if (!ownsOrder(member, order)) return error("Pesanan bukan milik Anda.");
        if (order.getDirection() != 0) return error("Hanya pesanan beli yang dapat ditandai telah dibayar.");
        if (order.getStatus() != 1) return error("Hanya pesanan yang sudah diterima dapat ditandai telah dibayar.");

        order.setStatus(2);
        order.setPayTime(DateUtil.getCurrentDate());
        CtcOrder saved = ctcOrderService.saveAndFlush(order);
        saved.setCurrentTime(DateUtil.getCurrentDate());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronizationAdapter() {
            @Override
            public void afterCommit() {
                sendNotification();
            }
        });
        return success(saved);
    }

    private void sendNotification() {
        String message = "Pengguna menandai pesanan CTC telah dibayar. Periksa penerimaan dana.";
        try {
            for (String admin : admins.split(",")) {
                sendEmailMsg(admin, message, "Pemberitahuan pembayaran CTC");
            }
        } catch (Exception emailError) {
            try {
                String[] phones = adminPhones.split(",");
                if (phones.length > 0 && smsProvider.sendSingleMessage(phones[0], message).getCode() != 0
                        && phones.length > 1) {
                    smsProvider.sendSingleMessage(phones[1], message);
                }
            } catch (Exception smsError) {
                LOG.warn("Pemberitahuan pembayaran CTC gagal dikirim.");
            }
        }
    }

    private void sendEmailMsg(String email, String msg, String subject)
            throws MessagingException, IOException, TemplateException {
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true);
        helper.setFrom(from);
        helper.setTo(email.trim());
        helper.setSubject(company + " - " + subject);
        Map<String, Object> model = new HashMap<>(1);
        model.put("msg", msg);
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_26);
        cfg.setClassForTemplateLoading(this.getClass(), "/templates");
        Template template = cfg.getTemplate("simpleMessage.ftl");
        helper.setText(FreeMarkerTemplateUtils.processTemplateIntoString(template, model), true);
        javaMailSender.send(mimeMessage);
    }
}

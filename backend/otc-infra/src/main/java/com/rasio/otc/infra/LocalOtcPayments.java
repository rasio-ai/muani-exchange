package com.rasio.otc.infra;

import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.PayMode;
import com.rasio.shared.constant.RealNameStatus;
import com.rasio.shared.entity.Advertise;
import com.rasio.shared.entity.BankInfo;
import com.rasio.shared.entity.Country;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class LocalOtcPayments {
    public static final String BANK = "BANK";
    public static final String GOPAY = "GOPAY";
    private static final Pattern INDONESIAN_PHONE = Pattern.compile("(?:\\+62|62|0)?(8[1-9][0-9]{7,11})");
    private static final Pattern BANK_ACCOUNT = Pattern.compile("[0-9]{8,19}");

    @PersistenceContext
    private EntityManager em;

    @Value("${rasio.otc.gopay.enabled:false}")
    private boolean goPayEnabled;
    @Value("${rasio.payment.idr.bank-names:}")
    private String bankNames = "";

    public boolean isGoPayEnabled() {
        return goPayEnabled;
    }

    public static boolean isIndonesianIdr(Country country) {
        return country != null && "62".equals(country.getAreaCode()) && "IDR".equals(country.getLocalCurrency());
    }

    public static boolean verifiedRecipient(Member member) {
        return member != null && member.getStatus() == CommonStatus.NORMAL && isIndonesianIdr(member.getCountry())
                && member.getRealNameStatus() == RealNameStatus.VERIFIED
                && StringUtils.hasText(member.getIdNumber()) && StringUtils.hasText(member.getRealName());
    }

    public static boolean fitsDecimal(BigDecimal value, int scale) {
        if (value == null) return false;
        if (value.signum() == 0) return true;
        BigDecimal exact = value.stripTrailingZeros();
        return exact.scale() <= scale && (long) exact.precision() - exact.scale() <= 18 - scale;
    }

    public static boolean positiveDecimal(BigDecimal value, int scale) {
        return value != null && value.signum() > 0 && fitsDecimal(value, scale);
    }

    public static String normalizePhone(String raw) {
        if (raw == null || raw.length() > 32) return null;
        java.util.regex.Matcher matcher = INDONESIAN_PHONE.matcher(raw.trim());
        return matcher.matches() ? "0" + matcher.group(1) : null;
    }

    public boolean isLocalBank(BankInfo bank) {
        if (bank == null || !StringUtils.hasText(bank.getBank()) || bank.getCardNo() == null) return false;
        String number = bank.getCardNo().trim();
        if (!BANK_ACCOUNT.matcher(number).matches() || number.matches("0+")) return false;
        for (String allowed : bankNames.split(",")) {
            if (allowed.trim().equalsIgnoreCase(bank.getBank().trim())) return true;
        }
        return false;
    }

    public BankInfo bankDestination(Member recipient) {
        if (!verifiedRecipient(recipient)) return null;
        BankInfo bank = recipient.getBankInfo();
        if (!isLocalBank(bank)) return null;
        BankInfo snapshot = new BankInfo();
        snapshot.setBank(bank.getBank().trim());
        snapshot.setBranch(bank.getBranch());
        snapshot.setCardNo(bank.getCardNo().trim());
        return snapshot;
    }

    public Set<String> adModes(Advertise ad) {
        Assert.isTrue(isIndonesianIdr(ad.getCountry()), "OTC hanya mendukung Rupiah Indonesia (IDR).");
        return requireModes(ad.getPayMode() == null ? null : ad.getPayMode().split(",", -1));
    }

    /** Iklan jual wajib menyediakan setiap tujuan yang ditawarkan. Iklan beli tidak menerima fiat. */
    public void requireAdDestinations(Set<String> modes, AdvertiseType type, Member advertiser) {
        if (type != AdvertiseType.SELL) return;
        if (modes.contains(BANK)) {
            Assert.notNull(bankDestination(advertiser), "Rekening bank Indonesia yang valid diperlukan.");
        }
        if (modes.contains(GOPAY)) {
            Assert.notNull(profilePhone(advertiser), "Daftarkan nomor GoPay terlebih dahulu.");
        }
    }

    public Set<String> requireModes(String... input) {
        Assert.notEmpty(input, "Pilih metode pembayaran IDR.");
        Set<String> modes = new LinkedHashSet<>();
        for (String raw : input) {
            String mode = raw == null ? "" : raw.trim();
            if (BANK.equals(mode) || PayMode.BANK.getCnName().equals(mode)) {
                modes.add(BANK);
            } else if (goPayEnabled && GOPAY.equals(mode)) {
                modes.add(GOPAY);
            } else {
                throw new IllegalArgumentException("Metode pembayaran tidak tersedia untuk OTC IDR.");
            }
        }
        return modes;
    }

    public String profilePhone(Member member) {
        if (!goPayEnabled || !verifiedRecipient(member)) return null;
        String registeredPhone = normalizePhone(member.getMobilePhone());
        if (registeredPhone == null) return null;
        List<?> rows = em.createNativeQuery("SELECT phone FROM otc_gopay_profile WHERE member_id = :member")
                .setParameter("member", member.getId()).getResultList();
        return !rows.isEmpty() && registeredPhone.equals(rows.get(0)) ? registeredPhone : null;
    }

    /**
     * Panggil setelah autentikasi ulang, dalam transaksi pengaturan akun.
     * Hapus hanya profil sendiri sebelum INSERT; nomor milik profil lain tidak boleh tertimpa.
     */
    public void saveProfile(Member member, String phone) {
        Assert.state(goPayEnabled && verifiedRecipient(member) && phone != null
                && phone.equals(normalizePhone(member.getMobilePhone())), "Nomor tujuan GoPay tidak valid.");
        if (profilePhone(member) != null) return;
        em.createNativeQuery("DELETE FROM otc_gopay_profile WHERE member_id = :member")
                .setParameter("member", member.getId()).executeUpdate();
        em.createNativeQuery("INSERT INTO otc_gopay_profile (member_id, phone) VALUES (:member, :phone)")
                .setParameter("member", member.getId()).setParameter("phone", phone).executeUpdate();
    }

    public static Long recipientId(Order order) {
        if (order.getAdvertiseType() == AdvertiseType.SELL) return order.getMemberId();
        if (order.getAdvertiseType() == AdvertiseType.BUY) return order.getCustomerId();
        return null;
    }

    public static boolean isParticipant(Order order, long viewerId) {
        return Objects.equals(order.getMemberId(), viewerId) || Objects.equals(order.getCustomerId(), viewerId);
    }

    /** Snapshot hanya INSERT; transaksi yang sama dengan pesanan dan mutasi saldo. */
    public void saveOrderDestination(Order order, long recipient, String phone) {
        Assert.state(goPayEnabled && order.getId() != null && hasGoPay(order) && Objects.equals(recipientId(order), recipient)
                && phone != null && phone.equals(normalizePhone(phone)), "Tujuan GoPay pesanan tidak valid.");
        int inserted = em.createNativeQuery("INSERT INTO otc_order_gopay_destination (order_id, recipient_id, phone) "
                        + "VALUES (:orderId, :recipient, :phone)")
                .setParameter("orderId", order.getId()).setParameter("recipient", recipient)
                .setParameter("phone", phone).executeUpdate();
        Assert.state(inserted == 1, "Gagal menyimpan tujuan GoPay pesanan.");
    }

    public String orderDestination(Order order, long viewerId) {
        if (!goPayEnabled || !isParticipant(order, viewerId) || !hasGoPay(order) || recipientId(order) == null) return null;
        List<?> rows = em.createNativeQuery("SELECT phone FROM otc_order_gopay_destination "
                        + "WHERE order_id = :orderId AND recipient_id = :recipient")
                .setParameter("orderId", order.getId()).setParameter("recipient", recipientId(order)).getResultList();
        return rows.isEmpty() ? null : (String) rows.get(0);
    }

    private static boolean hasGoPay(Order order) {
        return order.getPayMode() != null && Arrays.asList(order.getPayMode().split(",", -1)).contains(GOPAY);
    }
}

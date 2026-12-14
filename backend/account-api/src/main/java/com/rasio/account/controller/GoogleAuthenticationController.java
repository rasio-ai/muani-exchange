package com.rasio.account.controller;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.controller.BaseController;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.util.GoogleAuthenticatorUtil;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

@RestController
@RequestMapping("/google")
public class GoogleAuthenticationController extends BaseController {
    private static final String SETUP = "rasio.totp.setup";
    private static final long SETUP_TTL = TimeUnit.MINUTES.toMillis(5);

    @Autowired private MemberService memberService;
    @Value("${spark.system.name:Rasio}") private String issuer;

    @GetMapping("/yzgoogle")
    public MessageResult yzgoogle(@SessionAttribute(SESSION_MEMBER) AuthMember user, String codes) {
        Member member = memberService.findOne(user.getId());
        return enrolled(member) && validCode(member.getGoogleKey(), codes)
                ? success("Kode autentikator valid.") : error("Kode autentikator tidak valid.");
    }

    @GetMapping("/sendgoogle")
    public MessageResult sendgoogle(@SessionAttribute(SESSION_MEMBER) AuthMember user, HttpSession session) {
        Member member = memberService.findOne(user.getId());
        if (member == null || enrolled(member)) return error("Autentikator sudah aktif atau akun tidak tersedia.");
        String secret = GoogleAuthenticatorUtil.generateSecretKey();
        session.setAttribute(SETUP, new String[]{Long.toString(user.getId()), secret, Long.toString(System.currentTimeMillis())});
        JSONObject setup = new JSONObject();
        setup.put("link", GoogleAuthenticatorUtil.getQRBarcodeURL(member.getId().toString(), issuer, secret));
        setup.put("secret", secret);
        return success(setup);
    }

    @PostMapping("/jcgoogle")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult jcgoogle(String codes, @SessionAttribute(SESSION_MEMBER) AuthMember user, String password) throws Exception {
        Member member = memberService.findOne(user.getId());
        if (!enrolled(member) || !matchesPassword(member, password) || !validCode(member.getGoogleKey(), codes)) {
            return error("Kata sandi atau kode autentikator tidak valid.");
        }
        member.setGoogleDate(new Date());
        member.setGoogleState(0);
        member.setGoogleKey(null);
        memberService.saveAndFlush(member);
        return success("Autentikator dinonaktifkan.");
    }

    @PostMapping("/googleAuth")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult googleAuth(String codes, @SessionAttribute(SESSION_MEMBER) AuthMember user,
                                    String secret, String password, HttpSession session) throws Exception {
        Member member = memberService.findOne(user.getId());
        if (member == null || enrolled(member) || !matchesPassword(member, password)) {
            return error("Masukkan kata sandi akun. Autentikator aktif tidak dapat ditimpa.");
        }
        Object pending = session.getAttribute(SETUP);
        if (!(pending instanceof String[])) return error("Mulai pengaturan autentikator baru.");
        String[] setup = (String[]) pending;
        long now = System.currentTimeMillis();
        long issued = Long.parseLong(setup[2]);
        if (!Long.toString(user.getId()).equals(setup[0]) || !setup[1].equals(secret) || issued > now || now - issued > SETUP_TTL
                || !validCode(setup[1], codes)) return error("Kode atau sesi pengaturan tidak valid.");
        session.removeAttribute(SETUP);
        member.setGoogleState(1);
        member.setGoogleKey(setup[1]);
        member.setGoogleDate(new Date(now));
        memberService.saveAndFlush(member);
        return success("Autentikator diaktifkan.");
    }

    private boolean enrolled(Member member) {
        return member != null && Integer.valueOf(1).equals(member.getGoogleState());
    }

    private boolean validCode(String secret, String code) {
        return secret != null && secret.matches("[A-Z2-7]{16,64}") && code != null && code.matches("[0-9]{6}")
                && new GoogleAuthenticatorUtil().check_code(secret, Long.parseLong(code), System.currentTimeMillis());
    }

    private boolean matchesPassword(Member member, String password) throws Exception {
        if (password == null || password.length() > 128 || member.getPassword() == null) return false;
        byte[] actual = Md5.md5Digest(password + member.getSalt()).toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, member.getPassword().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }
}

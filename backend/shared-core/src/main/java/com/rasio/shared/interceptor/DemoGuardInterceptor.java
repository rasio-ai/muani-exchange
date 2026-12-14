package com.rasio.shared.interceptor;

import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.entity.transform.AuthMember;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.handler.HandlerInterceptorAdapter;
import org.springframework.web.util.UrlPathHelper;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.util.*;

/**
 * Public demo account (its credentials are published on /login). For the member ids of {@code tm.demo.member-ids} the
 * endpoints of {@code deny} answer {code 4030, "Disabled on the demo account"}: everything that touches credentials,
 * identity, withdrawals or other members. Trading (spot, swap, option, own spot<->swap transfer) is in other modules
 * and is not guarded.
 * <ul>
 * <li>Paths are relative to the context path, prefix matched; {@code allow} re-opens read-only paths under a denied prefix.</li>
 * <li>The path is the one Spring maps (decoded, ;params dropped), lower-cased, slashes collapsed, ".ext" suffix matched,
 * so "/X", "/x/", "//x" or "/x.json" cannot slip past.</li>
 * <li>Paths without a session (forgot password) match the {@code account} parameter against {@code tm.demo.accounts}.</li>
 * <li>Register it after MemberInterceptor (which puts a token login into the session). Empty member-ids = off.</li>
 * </ul>
 */
@Slf4j
public class DemoGuardInterceptor extends HandlerInterceptorAdapter {
    public static final int CODE = 4030;
    public static final String MESSAGE = "Disabled on the demo account";
    private static final UrlPathHelper PATHS = new UrlPathHelper();

    /** ucenter-api (/uc). Allowed there: login/logout, wallet + history views, security/account views, my-info. */
    public static final List<String> UCENTER_DENY = Arrays.asList(
            "/approve/change/avatar", "/approve/transaction/password", "/approve/update/transaction/password",
            "/approve/reset/transaction/password", "/approve/update/password", "/approve/bind", "/approve/update",
            "/approve/change/phone", "/approve/real/name", "/approve/certified/business/apply", "/approve/cancel/business",
            "/google", "/open", "/mobile", "/upload",
            "/reset/login/password", "/reset/email/code", "/bind/email/code", "/add/address/code",
            "/untie/email/code", "/update/email/code",
            "/withdraw", "/withdrawcode", "/transfer", "/legal-wallet-withdraw", "/legal-wallet-recharge",
            "/asset/wallet/trans-usd", "/asset/wallet/quick-exchange", "/asset/wallet/match", "/asset/wallet/reset-address",
            "/asset/wallet/deposit_add", "/cexchange/do-exchange",
            "/ctc/new-ctc-order", "/ctc/pay-ctc-order", "/ctc/cancel-ctc-order",
            "/redenvelope", "/promotion/promotioncard", "/activity/attend", "/member/sign-in", "/feedback");
    public static final List<String> UCENTER_ALLOW = Collections.emptyList();

    /** otc-api (/otc): P2P is with other members; the lists and order/ad details stay readable. */
    public static final List<String> OTC_DENY = Arrays.asList("/advertise", "/order");
    public static final List<String> OTC_ALLOW = Arrays.asList(
            "/advertise/all", "/advertise/self/all", "/advertise/detail", "/advertise/excellent", "/advertise/page",
            "/advertise/page-by-unit", "/advertise/member", "/advertise/newest",
            "/order/pre", "/order/detail", "/order/self");

    private final Set<Long> ids = new HashSet<>();
    private final Set<String> accounts = new HashSet<>();
    private final List<String> deny;
    private final List<String> allow;

    public DemoGuardInterceptor(String memberIds, String demoAccounts, List<String> deny, List<String> allow) {
        for (String s : split(memberIds)) ids.add(Long.valueOf(s));
        accounts.addAll(split(demoAccounts));
        this.deny = deny;
        this.allow = allow;
    }

    private static List<String> split(String csv) {
        List<String> out = new ArrayList<>();
        if (csv != null) for (String s : csv.split(",")) if (!s.trim().isEmpty()) out.add(s.trim().toLowerCase(Locale.ROOT));
        return out;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (ids.isEmpty()) return true;
        String path = normalize(PATHS.getPathWithinApplication(request));
        if (!matchesAny(path, deny) || matchesAny(path, allow) || !isDemo(request)) return true;
        log.info("demo guard: refused {}", path);
        MemberInterceptor.ajaxReturn(response, CODE, MESSAGE);
        return false;
    }

    private boolean isDemo(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object user = session == null ? null : session.getAttribute(SysConstant.SESSION_MEMBER);
        if (user instanceof AuthMember && ids.contains(((AuthMember) user).getId())) return true;
        String account = request.getParameter("account");
        return account != null && accounts.contains(account.trim().toLowerCase(Locale.ROOT));
    }

    static String normalize(String raw) {
        String p = (raw == null ? "" : raw).toLowerCase(Locale.ROOT).replaceAll("/{2,}", "/");
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p;
    }

    /** exact, a sub path, or Spring's suffix match ("/a/b.json" maps to "/a/b"). */
    private static boolean matchesAny(String path, List<String> prefixes) {
        for (String p : prefixes) {
            if (path.equals(p) || path.startsWith(p + "/") || path.startsWith(p + ".")) return true;
        }
        return false;
    }
}

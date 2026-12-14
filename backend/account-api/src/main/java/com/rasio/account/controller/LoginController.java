package com.rasio.account.controller;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.exception.AuthenticationException;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.util.MessageResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.Collections;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

@RestController
public class LoginController {
    private final MemberService members;
    private final LocaleMessageSourceService messages;

    public LoginController(MemberService members, LocaleMessageSourceService messages) {
        this.members = members;
        this.messages = messages;
    }

    @PostMapping("/login")
    public MessageResult login(HttpServletRequest request, String username, String password) throws Exception {
        if (username == null || username.trim().isEmpty() || username.length() > 193
                || password == null || password.isEmpty() || password.length() > 128) {
            return MessageResult.error(messages.getMessage("USER_PASSWORD_ERROR"));
        }
        Member member;
        try {
            member = members.login(username.trim(), password);
        } catch (AuthenticationException e) {
            return MessageResult.error(messages.getMessage("USER_PASSWORD_ERROR"));
        }
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        HttpSession session = request.getSession(true);
        session.setAttribute(SESSION_MEMBER, AuthMember.toAuthMember(member));
        return MessageResult.getSuccessInstance("OK", Collections.singletonMap("token", session.getId()));
    }

    @PostMapping("/loginout")
    public MessageResult loginOut(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return MessageResult.success(messages.getMessage("LOGOUT_SUCCESS"));
    }

    @PostMapping("/check/login")
    public MessageResult checkLogin(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return MessageResult.getSuccessInstance("OK", session != null && session.getAttribute(SESSION_MEMBER) != null);
    }
}

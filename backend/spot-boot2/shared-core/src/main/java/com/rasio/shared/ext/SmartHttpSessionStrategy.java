package com.rasio.shared.ext;

import org.apache.commons.lang.StringUtils;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.HeaderHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Collections;
import java.util.List;


/**
 * ponytail: S2 = port MEKANIS dari HttpSessionStrategy (Spring Session 1.x, dihapus di 2.x) ke HttpSessionIdResolver agar compile hijau.
 * Perilaku sama dgn versi lama (param x-auth-token > header x-auth-token > cookie) tetapi BELUM diverifikasi runtime. TODO S5: uji auth nyata.
 */
public class SmartHttpSessionStrategy implements HttpSessionIdResolver {
    private final CookieHttpSessionIdResolver browser;
    private final HeaderHttpSessionIdResolver api;
    private final String tokenName = "x-auth-token";

    public SmartHttpSessionStrategy(CookieHttpSessionIdResolver browser, HeaderHttpSessionIdResolver api) {
        this.browser = browser;
        this.api = api;
    }

    @Override
    public List<String> resolveSessionIds(HttpServletRequest request) {
        String paramToken = request.getParameter(tokenName);
        if (StringUtils.isNotEmpty(paramToken)) {
            return Collections.singletonList(paramToken);
        }
        return getStrategy(request).resolveSessionIds(request);
    }

    @Override
    public void setSessionId(HttpServletRequest request, HttpServletResponse response, String sessionId) {
        getStrategy(request).setSessionId(request, response, sessionId);
    }

    @Override
    public void expireSession(HttpServletRequest request, HttpServletResponse response) {
        getStrategy(request).expireSession(request, response);
    }

    private HttpSessionIdResolver getStrategy(HttpServletRequest request) {
        String authType = request.getHeader(tokenName);
        if (authType == null) {
            return this.browser;
        } else {
            return this.api;
        }
    }
}

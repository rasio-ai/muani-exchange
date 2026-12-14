package com.rasio.shared.ext;

import org.springframework.session.web.http.CookieHttpSessionStrategy;
import org.springframework.session.web.http.HeaderHttpSessionStrategy;

/** Preserve the legacy bean type; the candidate accepts only the server-issued session header. */
public class SmartHttpSessionStrategy extends HeaderHttpSessionStrategy {
    public SmartHttpSessionStrategy(CookieHttpSessionStrategy unusedCookie, HeaderHttpSessionStrategy unusedHeader) {
        setHeaderName("x-auth-token");
    }
}

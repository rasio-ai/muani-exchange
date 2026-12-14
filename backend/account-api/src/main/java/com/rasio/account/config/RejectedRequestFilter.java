package com.rasio.account.config;

import java.io.IOException;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import lombok.extern.slf4j.Slf4j;

/**
 * S1g-F3: StrictHttpFirewall (Spring Security 4.2, di dalam springSecurityFilterChain) menolak URL tak ternormalisasi
 * (mis. /uc/storage/public/../private/x.png) dengan RequestRejectedException. Spring Security 4.2 tidak punya
 * RequestRejectedHandler, jadi exception lolos ke Tomcat dan menjadi HTTP 500 + log ERROR. Filter ini dipasang SEBELUM
 * rantai Security dan hanya mengubah status menjadi 400; firewall tidak dilonggarkan, request tetap ditolak sebelum controller.
 * ponytail: berlaku untuk semua path (penolakan firewall tidak spesifik /storage); tanpa body agar tidak memicu error dispatch
 * ke /error (MemberInterceptor). Upgrade ke RequestRejectedHandler bila Spring Security >= 5.4.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RejectedRequestFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (RequestRejectedException e) {
            log.warn("request rejected by firewall: {}", e.getMessage()); // tanpa stack trace, tanpa URL mentah dari klien
            if (!response.isCommitted()) {
                response.resetBuffer();
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            }
        }
    }
}

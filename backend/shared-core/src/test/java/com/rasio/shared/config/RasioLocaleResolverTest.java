package com.rasio.shared.config;

import java.util.Locale;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.Assert.assertEquals;

public class RasioLocaleResolverTest {
    @Test
    public void indonesianDefaultAndLegacyCodesKeepEnglishAvailable() {
        RasioLocaleResolver resolver = new RasioLocaleResolver();
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertEquals(RasioLocaleResolver.INDONESIAN, resolver.resolveLocale(request));
        request.addHeader("lang", "zh_CN");
        assertEquals(RasioLocaleResolver.INDONESIAN, resolver.resolveLocale(request));
        request.setParameter("lang", "en_US");
        assertEquals(Locale.US, resolver.resolveLocale(request));
    }
}

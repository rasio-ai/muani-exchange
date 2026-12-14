package com.rasio.shared.config;

import org.springframework.web.servlet.LocaleResolver;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Locale;

/** Bahasa Indonesia sebagai default; kode locale lama tetap diterima. */
public final class RasioLocaleResolver implements LocaleResolver {
    public static final Locale INDONESIAN = Locale.forLanguageTag("id-ID");

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        Locale selected = parse(request.getParameter("lang"));
        if (selected == null) selected = parse(request.getHeader("lang"));
        if (selected == null && request.getHeader("Accept-Language") != null) {
            java.util.Enumeration<Locale> preferred = request.getLocales();
            while (selected == null && preferred.hasMoreElements()) selected = parse(preferred.nextElement().toLanguageTag());
        }
        return selected == null ? INDONESIAN : selected;
    }

    static Locale parse(String raw) {
        if (raw == null || raw.length() > 24) return null;
        String tag = raw.trim();
        if (tag.length() > 1 && tag.startsWith("\"") && tag.endsWith("\"")) tag = tag.substring(1, tag.length() - 1);
        tag = tag.replace('_', '-');
        if (!tag.matches("[A-Za-z]{2}(-[A-Za-z]{2})?")) return null;
        switch (Locale.forLanguageTag(tag).getLanguage()) {
            case "id": case "in": case "zh": return INDONESIAN;
            case "en": return Locale.US;
            case "de": return Locale.GERMANY;
            case "es": return Locale.forLanguageTag("es-ES");
            case "fr": return Locale.FRANCE;
            case "it": return Locale.ITALY;
            case "ja": return Locale.JAPAN;
            case "ko": return Locale.KOREA;
            default: return null;
        }
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException("Kirim bahasa pilihan pada parameter atau header lang.");
    }
}

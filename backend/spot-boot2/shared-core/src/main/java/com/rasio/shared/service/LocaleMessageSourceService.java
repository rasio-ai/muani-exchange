package com.rasio.shared.service;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Locale;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 30 Januari 2020
 */
@Component
public class LocaleMessageSourceService {
    @Resource
    private MessageSource messageSource;

    /**
     * @param code : Kunci yang sesuai pada konfigurasi messages.
     * @return
     */
    public String getMessage(String code){
        return getMessage(code,null);
    }

    /**
     *
     * @param code : Kunci yang sesuai pada konfigurasi messages.
     * @param args : Parameter array.
     * @return
     */
    public String getMessage(String code,Object[] args){
        return getMessage(code, args,"");
    }


    /**
     *
     * @param code : Kunci yang sesuai pada konfigurasi messages.
     * @param args : Parameter array.
     * @param defaultMessage : Nilai bawaan jika kunci tidak ditetapkan.
     * @return
     */
    public String getMessage(String code,Object[] args,String defaultMessage){
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(code, args, defaultMessage, locale);
    }

}

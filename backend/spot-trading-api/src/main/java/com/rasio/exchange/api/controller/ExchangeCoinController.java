package com.rasio.exchange.api.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rasio.shared.controller.BaseController;
import com.rasio.exchange.core.service.ExchangeCoinService;
import com.rasio.shared.util.MessageResult;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Title: ${file_name}
 * @Description:
 * @date 2019/4/1816:54
            */
    @RestController
    @RequestMapping("exchange-coin")
    public class ExchangeCoinController extends BaseController {
        @Autowired
        private ExchangeCoinService service;

        //Ambil aset kuotasi
        @RequestMapping("base-symbol")
    public MessageResult baseSymbol() {
        List<String> baseSymbol = service.getBaseSymbol();
        if (baseSymbol != null && baseSymbol.size() > 0) {
            return success(baseSymbol);
        }
        return error("Simbol aset dasar tidak tersedia");

    }

}

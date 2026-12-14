package com.rasio.swap.trading.controller;

import com.rasio.shared.controller.BaseController;

import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rasio.shared.util.MessageResult;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Title: ${file_name}
 * @Description:
 * @date 2019/4/1816:54
            */
@RestController
@RequestMapping("coin")
public class ContractCoinController extends BaseController {

    @Autowired
    private ContractCoinService coinService;

    @Autowired
    private ContractOrderEntrustService orderEntrustService;

    @Autowired
    private ContractCoinMatchFactory factory;

    //Ambil aset kuotasi
    @RequestMapping("base-symbol")
    public MessageResult baseSymbol() {
        List<String> baseSymbol = coinService.getBaseSymbol();
        if (baseSymbol != null && baseSymbol.size() > 0) {
            return success(baseSymbol);
        }
        return error("Simbol aset dasar tidak tersedia");
    }

    /**
     * Ambil informasi kontrak
     * @param symbol
     * @return
     */
    @RequestMapping("coin-info")
    public MessageResult coinInfo(String symbol) {

        ContractCoin coin = coinService.findBySymbol(symbol);
        if(coin == null) {
            return error("Pasangan perdagangan kontrak tidak ditemukan");
        }
        return success(coin);
    }

}

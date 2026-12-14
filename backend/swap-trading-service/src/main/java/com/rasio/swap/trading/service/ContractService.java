package com.rasio.swap.trading.service;

import com.rasio.swap.core.service.ContractCoinService;
import com.rasio.swap.core.service.ContractOrderEntrustService;

import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.shared.service.Base.BaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ContractService  extends BaseService {

    @Autowired
    private ContractCoinMatchFactory contractCoinMatchFactory; // Factory mesin kontrak

    @Autowired
    private ContractCoinService contractCoinService; // Layanan pasangan perdagangan kontrak

    @Autowired
    private ContractOrderEntrustService contractOrderEntrustService; // Layanan order kontrak
}

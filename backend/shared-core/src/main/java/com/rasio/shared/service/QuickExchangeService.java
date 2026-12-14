package com.rasio.shared.service;

import com.rasio.shared.dao.QuickExchangeDao;
import com.rasio.shared.entity.PromotionCardOrder;
import com.rasio.shared.entity.QuickExchange;
import com.rasio.shared.service.Base.BaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class QuickExchangeService extends BaseService {
    @Autowired
    private QuickExchangeDao quickExchangeDao;

    public List<QuickExchange> findAllByMemberId(Long memberId) {
        return quickExchangeDao.findAllByMemberId(memberId);
    }

    public QuickExchange save(QuickExchange qe) {
        return quickExchangeDao.save(qe);
    }
}

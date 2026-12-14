package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.SmsDao;
import com.rasio.shared.dto.SmsDTO;
import com.rasio.shared.service.Base.BaseService;

/**
 * @Description:
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date: create in 9:44 2019/6/28
 * @Modified:
 */
@Service
public class SmsService extends BaseService{
    
    @Autowired
    private SmsDao smsDao;

    /**
     * Ambil konfigurasi SMS yang valid
     * @return
     */
    public SmsDTO getByStatus(){
        return smsDao.findBySmsStatus();
    }
    
    
}

package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.MemberSignRecordDao;
import com.rasio.shared.entity.MemberSignRecord;
import com.rasio.shared.service.Base.TopBaseService;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description:
 * @date 2019/5/410:19
 */
@Service
public class MemberSignRecordService extends TopBaseService<MemberSignRecord, MemberSignRecordDao> {
    @Override
    @Autowired
    public void setDao(MemberSignRecordDao dao) {
        super.setDao(dao);
    }
}

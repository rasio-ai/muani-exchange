package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.constant.SignStatus;
import com.rasio.shared.dao.SignDao;
import com.rasio.shared.entity.Sign;
import com.rasio.shared.service.Base.TopBaseService;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description:
 * @date 2019/5/311:11
 */
@Service
public class SignService extends TopBaseService<Sign, SignDao> {


    @Override
    @Autowired
    public void setDao(SignDao dao) {
        super.setDao(dao);
    }

    public Sign fetchUnderway() {
        return dao.findByStatus(SignStatus.UNDERWAY);
    }

    /**
     * Tutup lebih awal
     *
     * @param sign Tutup lebih awal
     */
    public void earlyClosing(Sign sign) {
        sign.setStatus(SignStatus.FINISH);
        dao.save(sign);
    }

}

package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.MemberLevelDao;
import com.rasio.shared.entity.MemberLevel;
import com.rasio.shared.service.Base.BaseService;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/12/26 17:26
 */
@Service
public class MemberLevelService extends BaseService {
    @Autowired
    private MemberLevelDao memberLevelDao;

    @Override
    public List<MemberLevel> findAll(){
        return memberLevelDao.findAll();
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Ambil satu entri berdasarkan id
     * @date 2019/12/27 10:54
     */
    public MemberLevel findOne(Long id){
        return  memberLevelDao.findById(id).orElse(null);
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Cari tingkat bawaan anggota
     * @date 2019/12/26 17:58
     */
    public MemberLevel findDefault() {
        return memberLevelDao.findOneByIsDefault(true);
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Tidak termasuk entri dengan status pembaruan false.
     * @date 2019/12/27 11:02
     */
    public int updateDefault() {
       return memberLevelDao.updateDefault();
    }

    public MemberLevel save(MemberLevel memberLevel) {
        return memberLevelDao.save(memberLevel);
    }
}

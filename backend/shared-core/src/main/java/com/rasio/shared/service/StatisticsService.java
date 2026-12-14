package com.rasio.shared.service;

import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.constant.OrderStatus;
import com.rasio.shared.dao.MemberDao;
import com.rasio.shared.dao.OrderDao;
import com.rasio.shared.entity.QMember;
import com.rasio.shared.entity.Statistics;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.EnumHelperUtil;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Layanan statistik
 * @date 2019/1/8 16:21
 */
@Service
public class StatisticsService extends BaseService {
    @PersistenceContext
    private EntityManager em;

    @Autowired
    private MemberDao memberDao;
    @Autowired
    private OrderDao orderDao;
    /**
     * @param sql Harus memuat dua placeholder: startTime dan endTime
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Ambil data statistik
     * @date 2019/1/9 15:25
     */
    public List getStatistics(String startTime, String endTime, String sql) {
        Query query = em.createNativeQuery(sql);
        query.setParameter("startTime", startTime);
        query.setParameter("endTime", endTime);
        List resultList = query.getResultList();
        return resultList;
    }

    /**
     * Hitung jumlah pendaftar dalam beberapa hari terakhir
     * @param day
     * @return
     */
    public  int getLatelyRegMember(int day){
        Date startTime = DateUtil.strToDate(DateUtil.getPastDate(day)+" 00:00:00");
        Date endTime = DateUtil.strToDate(DateUtil.getDate()+" 23:59:59");
        return memberDao.countByRegistrationTimeBetween(startTime,endTime);
    }

    /**
     * Cari jumlah order dalam rentang waktu tertentu; status bernilai -1 mencakup semua status
     * @param startTime
     * @param endTime
     * @param status
     * @return
     */
    public  int getLatelyOrder(String startTime,String endTime,int status){
        Date startTimeDate = DateUtil.strToDate(startTime +" 00:00:00");
        Date endTimeDate = DateUtil.strToDate(endTime +" 23:59:59");
        if(status<0){
            return orderDao.countByCreateTimeBetween(startTimeDate,endTimeDate);
        }
        OrderStatus orderStatus = EnumHelperUtil.indexOf(OrderStatus.class,status);
        return orderDao.countByStatusAndCreateTimeBetween(orderStatus,startTimeDate,endTimeDate);
    }
    //Hitung jumlah order berdasarkan status
    public  int getLatelyOrder(OrderStatus status){
        return orderDao.countByStatus(status);
    }
    public  int getLatelyAdvertise(int i){

        return 0;
    }
}

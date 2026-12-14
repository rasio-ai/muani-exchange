package com.rasio.shared.service;

import com.rasio.shared.dao.LockedOrderDetailDao;
import com.rasio.shared.dao.MiningOrderDetailDao;
import com.rasio.shared.entity.LockedOrderDetail;
import com.rasio.shared.entity.MiningOrderDetail;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.querydsl.core.types.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class LockedOrderDetailService {
    @Autowired
    private LockedOrderDetailDao lockedOrderDetailDao;

    public LockedOrderDetail findOne(Long id) {
        return lockedOrderDetailDao.findById(id).orElse(null);
    }

    public LockedOrderDetail save(LockedOrderDetail lockedOrderDetail) {
        return lockedOrderDetailDao.save(lockedOrderDetail);
    }

    public LockedOrderDetail saveAndFlush(LockedOrderDetail lockedOrderDetail) {
        return lockedOrderDetailDao.saveAndFlush(lockedOrderDetail);
    }

    public Page<LockedOrderDetail> findAll(Predicate predicate, Pageable pageable){
        return lockedOrderDetailDao.findAll(predicate, pageable);
    }

    public Page<LockedOrderDetail> findAllByMemberId(Long memberId, int pageNo, int pageSize) {
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<LockedOrderDetail> specification = new Criteria<LockedOrderDetail>();
        specification.add(Restrictions.eq("memberId", memberId, false));

        return lockedOrderDetailDao.findAll(specification, pageRequest);
    }

    public Page<LockedOrderDetail> findAllByMiningOrderId(Long lockedOrderId, int pageNo, int pageSize) {
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<LockedOrderDetail> specification = new Criteria<LockedOrderDetail>();
        specification.add(Restrictions.eq("lockedOrderId", lockedOrderId, false));

        return lockedOrderDetailDao.findAll(specification, pageRequest);
    }
}

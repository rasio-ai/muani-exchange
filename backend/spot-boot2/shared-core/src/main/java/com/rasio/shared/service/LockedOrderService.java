package com.rasio.shared.service;

import com.rasio.shared.dao.LockedOrderDao;
import com.rasio.shared.dao.MiningOrderDao;
import com.rasio.shared.entity.LockedOrder;
import com.rasio.shared.entity.MiningOrder;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
@Service
public class LockedOrderService  extends BaseService {
    @Autowired
    private LockedOrderDao lockedOrderDao;

    public LockedOrder findOne(Long id) {
        return lockedOrderDao.findById(id).orElse(null);
    }

    public LockedOrder save(LockedOrder lockedOrder) {
        return lockedOrderDao.save(lockedOrder);
    }

    public LockedOrder saveAndFlush(LockedOrder lockedOrder) {
        return lockedOrderDao.saveAndFlush(lockedOrder);
    }

    public Page<LockedOrder> findAll(Predicate predicate, Pageable pageable){
        return lockedOrderDao.findAll(predicate, pageable);
    }

    public List<LockedOrder> findAllByMemberId(Long memberId){
        return lockedOrderDao.findAllByMemberId(memberId);
    }

    public List<LockedOrder> findAllByActivityId(Long activityId){
        return lockedOrderDao.findAllByActivityId(activityId);
    }

    public List<LockedOrder> findAllByMemberIdAndActivityId(Long memberId, Long activityId){
        return lockedOrderDao.findAllByMemberIdAndActivityId(memberId, activityId);
    }

    public List<LockedOrder> findAllByLockedStatus(int lockedStatus){
        return lockedOrderDao.findAllByLockedStatus(lockedStatus);
    }

    public Page<LockedOrder> findAllByMemberIdPage(Long memberId, int pageNo, int pageSize){
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<LockedOrder> specification = new Criteria<LockedOrder>();
        specification.add(Restrictions.eq("memberId", memberId, false));

        return lockedOrderDao.findAll(specification, pageRequest);
    }
}

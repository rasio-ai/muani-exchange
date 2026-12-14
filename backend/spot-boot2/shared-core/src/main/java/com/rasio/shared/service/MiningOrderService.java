package com.rasio.shared.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.MiningOrderDao;
import com.rasio.shared.entity.Activity;
import com.rasio.shared.entity.MiningOrder;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;
@Service
public class MiningOrderService extends BaseService {
	@Autowired
	private MiningOrderDao miningOrderDao;
	
	public MiningOrder findOne(Long id) {
		return miningOrderDao.findById(id).orElse(null);
	}
	
    public MiningOrder save(MiningOrder miningOrder) {
        return miningOrderDao.save(miningOrder);
    }

    public MiningOrder saveAndFlush(MiningOrder miningOrder) {
        return miningOrderDao.saveAndFlush(miningOrder);
    }
    
    public Page<MiningOrder> findAll(Predicate predicate, Pageable pageable){
    	return miningOrderDao.findAll(predicate, pageable);
    }
    
	public List<MiningOrder> findAllByMemberId(Long memberId){
		return miningOrderDao.findAllByMemberId(memberId);
	}
	
	public List<MiningOrder> findAllByActivityId(Long activityId){
		return miningOrderDao.findAllByActivityId(activityId);
	}
	
	public List<MiningOrder> findAllByMemberIdAndActivityId(Long memberId, Long activityId){
		return miningOrderDao.findAllByMemberIdAndActivityId(memberId, activityId);
	}
	
	public List<MiningOrder> findAllByMiningStatus(int miningStatus){
		return miningOrderDao.findAllByMiningStatus(miningStatus);
	}
	
	public Page<MiningOrder> findAllByMemberIdPage(Long memberId, int pageNo, int pageSize){
		Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<MiningOrder> specification = new Criteria<MiningOrder>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        
        return miningOrderDao.findAll(specification, pageRequest);
	}
}

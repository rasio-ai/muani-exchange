package com.rasio.shared.dao;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.MiningOrder;
import com.rasio.shared.entity.MiningOrderDetail;

@Repository
public interface MiningOrderDetailDao  extends BaseDao<MiningOrderDetail> {
	
	List<MiningOrderDetail> findAllByMemberId(Long memberId);
	
}

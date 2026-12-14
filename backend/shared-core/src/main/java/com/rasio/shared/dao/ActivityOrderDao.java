package com.rasio.shared.dao;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.ActivityOrder;


@Repository
public interface ActivityOrderDao extends  BaseDao<ActivityOrder> {
	
	List<ActivityOrder> getAllByActivityIdEquals(Long activityId);
	List<ActivityOrder> getAllByMemberIdAndActivityIdEquals(Long memberId, Long activityId);
	
}

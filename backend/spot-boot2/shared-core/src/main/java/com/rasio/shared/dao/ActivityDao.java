package com.rasio.shared.dao;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.stereotype.Repository;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Activity;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.MemberTransaction;

@Repository
public interface ActivityDao extends  BaseDao<Activity> {
	
    List<Activity> findAllByStep(int step);

    List<Activity> findAllByTypeAndStep(int type, int step);
}

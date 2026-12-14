package com.rasio.shared.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.LockedOrderDetail;
import com.rasio.shared.entity.MiningOrderDetail;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LockedOrderDetailDao extends BaseDao<LockedOrderDetail> {
    List<LockedOrderDetail> findAllByMemberId(Long memberId);
}

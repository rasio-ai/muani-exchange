package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.BusinessCancelApply;
import com.rasio.shared.entity.Member;

/**
 * @author jiangtao
 * @date 2019/5/17
 */
public interface BusinessCancelApplyDao extends BaseDao<BusinessCancelApply>{

    List<BusinessCancelApply> findByMemberAndStatusOrderByIdDesc(Member member , CertifiedBusinessStatus status);

    List<BusinessCancelApply> findByMemberOrderByIdDesc(Member member);

    long countAllByStatus(CertifiedBusinessStatus status);
}

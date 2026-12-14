package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.BusinessAuthApply;
import com.rasio.shared.entity.Member;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/7
 */
public interface BusinessAuthApplyDao extends BaseDao<BusinessAuthApply> {

    List<BusinessAuthApply> findByMemberOrderByIdDesc(Member member);

    List<BusinessAuthApply> findByMemberAndCertifiedBusinessStatusOrderByIdDesc(Member member, CertifiedBusinessStatus certifiedBusinessStatus);

    long countAllByCertifiedBusinessStatus(CertifiedBusinessStatus status);

}

package com.rasio.shared.dao;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.CtcAcceptor;
import com.rasio.shared.entity.Member;

@Repository
public interface CtcAcceptorDao  extends  BaseDao<CtcAcceptor>  {
	List<CtcAcceptor> findAllByStatus(int status);
	List<CtcAcceptor> findAllByMember(Member member);
}

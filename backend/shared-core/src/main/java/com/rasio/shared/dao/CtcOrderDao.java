package com.rasio.shared.dao;

import java.util.List;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.CtcOrder;
import com.rasio.shared.entity.Member;

@Repository
public interface CtcOrderDao  extends  BaseDao<CtcOrder>{
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CtcOrder o where o.id = :id")
    CtcOrder findForUpdate(@Param("id") Long id);

	Coin findByUnit(String unit);
	
	List<CtcOrder> findAllByMember(Member member);
    
    List<CtcOrder> findAllByAcceptor(Member acceptor);
    
    List<CtcOrder> findAllByStatus(int status);
    
    List<CtcOrder> findAllByMemberAndStatus(Member member, int status);
    
    List<CtcOrder> findAllByAcceptorAndStatus(Member acceptor, int status);

	List<CtcOrder> findAllByIdAndMember(Long id, Member member);
}

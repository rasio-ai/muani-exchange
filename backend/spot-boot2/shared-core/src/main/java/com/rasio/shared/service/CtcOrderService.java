package com.rasio.shared.service;

import static com.rasio.shared.entity.QCtcOrder.ctcOrder;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.CtcOrderDao;
import com.rasio.shared.entity.CtcOrder;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.SysAdvertise;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.jpa.impl.JPAQuery;

@Service
public class CtcOrderService extends BaseService {
	@Autowired
    private CtcOrderDao ctcOrderDao;
	
	public CtcOrder findOne(Long id) {
		return ctcOrderDao.findById(id).orElse(null);
	}
	
    public CtcOrder save(CtcOrder order) {
        return ctcOrderDao.save(order);
    }

    public CtcOrder saveAndFlush(CtcOrder order) {
        return ctcOrderDao.saveAndFlush(order);
    }
    
    public List<CtcOrder> findAllByStatus(int status) {
        return ctcOrderDao.findAllByStatus(status);
    }
    
    public List<CtcOrder> findAllByMemberAndStatus(Member member, int status) {
        return ctcOrderDao.findAllByMemberAndStatus(member, status);
    }
    
    public CtcOrder findById(Long id) {
        return ctcOrderDao.findById(id).orElse(null);
    }
    
    public List<CtcOrder> findAllByIdAndMember(Long id, Member member) {
    	return ctcOrderDao.findAllByIdAndMember(id, member);
    }
    
    public Page<CtcOrder> findAll(Predicate predicate, Pageable pageable){
    	return ctcOrderDao.findAll(predicate, pageable);
    }
    
    public Page<CtcOrder> queryByMember(Member member, Integer pageNo, Integer pageSize){
    	//Cara pengurutan (untuk urutan menurun, gunakan Criteria.sort("id","createTime.desc") ) //Parameter berupa nama field pada kelas entitas
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo-1, pageSize, orders);
        //Kriteria kueri
        Criteria<CtcOrder> specification = new Criteria<CtcOrder>();

        specification.add(Restrictions.eq("member", member, false));
        
        return ctcOrderDao.findAll(specification, pageRequest);
    }
    
    public List<CtcOrder> findAll(List<Predicate> predicateList) {
        List<CtcOrder> list;
        JPAQuery<CtcOrder> jpaQuery = queryFactory.selectFrom(ctcOrder);
        if (predicateList != null) {
            jpaQuery.where(predicateList.toArray(new Predicate[predicateList.size()]));
        }
        list = jpaQuery.orderBy(new OrderSpecifier<>(Order.DESC, ctcOrder.createTime)).fetch();
        return list;
    }
}

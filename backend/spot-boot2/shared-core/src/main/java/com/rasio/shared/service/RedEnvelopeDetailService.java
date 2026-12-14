package com.rasio.shared.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.RedEnvelopeDetailDao;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.RedEnvelopeDetail;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;

@Service
public class RedEnvelopeDetailService extends BaseService{
	@Autowired
	private RedEnvelopeDetailDao redEnvelopeDetailDao;
	

	public List<RedEnvelopeDetail> findByEnvelopeIdAndMemberId(Long envelopeId, Long memberId){
		return redEnvelopeDetailDao.findAllByEnvelopeIdAndMemberId(envelopeId, memberId);
	}
	
	public List<RedEnvelopeDetail> findAllByEnvelopeId(Long envelopeId) {
		return redEnvelopeDetailDao.findAllByEnvelopeId(envelopeId);
	}
	
	public RedEnvelopeDetail findOne(Long id) {
		return redEnvelopeDetailDao.findById(id).orElse(null);
	}
	
    public RedEnvelopeDetail save(RedEnvelopeDetail detail) {
        return redEnvelopeDetailDao.save(detail);
    }

    public RedEnvelopeDetail saveAndFlush(RedEnvelopeDetail detail) {
        return redEnvelopeDetailDao.saveAndFlush(detail);
    }
    
    public RedEnvelopeDetail findById(Long id) {
        return redEnvelopeDetailDao.findById(id).orElse(null);
    }
    
    public Page<RedEnvelopeDetail> findAll(Predicate predicate, Pageable pageable){
    	return redEnvelopeDetailDao.findAll(predicate, pageable);
    }
    
    public Page<RedEnvelopeDetail> findByEnvelope(Long envelopeId, int pageNo, int pageSize){
    	//Cara pengurutan (untuk urutan menurun, gunakan Criteria.sort("id","createTime.desc") ) //Parameter berupa nama field pada kelas entitas
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo, pageSize, orders);
        //Kriteria kueri
        Criteria<RedEnvelopeDetail> specification = new Criteria<RedEnvelopeDetail>();
        specification.add(Restrictions.eq("envelopeId", envelopeId, false));
        return redEnvelopeDetailDao.findAll(specification, pageRequest);
    }
}

package com.rasio.shared.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.RedEnvelopeDao;
import com.rasio.shared.dao.RedEnvelopeDetailDao;
import com.rasio.shared.entity.RedEnvelope;
import com.rasio.shared.entity.RedEnvelopeDetail;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;

@Service
public class RedEnvelopeService extends BaseService {
	
	@Autowired
	private RedEnvelopeDao redEnvelopeDao;
	
	@Autowired
	private RedEnvelopeDetailDao redEnvelopeDetailDao;
	
	public RedEnvelope findByEnvelopeNo(String envelopeNo) {
		return redEnvelopeDao.findByEnvelopeNo(envelopeNo);
	}

	public List<RedEnvelope> findAllByMemberId(Long memberId){
		return redEnvelopeDao.findAllByMemberId(memberId);
	}
	public List<RedEnvelope> findAllByState(int state){
		return redEnvelopeDao.findAllByState(state);
	}
	public RedEnvelope findOne(Long id) {
		return redEnvelopeDao.findById(id).orElse(null);
	}
	
    public RedEnvelope save(RedEnvelope envelope) {
        return redEnvelopeDao.save(envelope);
    }

    public RedEnvelope saveAndFlush(RedEnvelope envelope) {
        return redEnvelopeDao.saveAndFlush(envelope);
    }
    
    public RedEnvelope findById(Long id) {
        return redEnvelopeDao.findById(id).orElse(null);
    }
    
    public Page<RedEnvelope> findAll(Predicate predicate, Pageable pageable){
    	return redEnvelopeDao.findAll(predicate, pageable);
    }
    
    public Page<RedEnvelope> findByMember(Long memberId, int pageNo, int pageSize){
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo, pageSize, orders);
        //Kriteria kueri
        Criteria<RedEnvelope> specification = new Criteria<RedEnvelope>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        return redEnvelopeDao.findAll(specification, pageRequest);
    }
}

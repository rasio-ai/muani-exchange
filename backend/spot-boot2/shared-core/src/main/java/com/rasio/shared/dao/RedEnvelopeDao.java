package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.RedEnvelope;

public interface RedEnvelopeDao extends BaseDao<RedEnvelope>{
	
	RedEnvelope findByEnvelopeNo(String envelopeNo);
	
	List<RedEnvelope> findAllByMemberId(Long memberId);
	
	List<RedEnvelope> findAllByState(int state);
}

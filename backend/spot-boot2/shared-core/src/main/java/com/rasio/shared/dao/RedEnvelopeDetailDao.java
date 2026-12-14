package com.rasio.shared.dao;

import java.util.List;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.RedEnvelopeDetail;

public interface RedEnvelopeDetailDao  extends BaseDao<RedEnvelopeDetail>{
	
	List<RedEnvelopeDetail> findAllByEnvelopeIdAndMemberId(Long envelopeId, Long memberId);
	
	List<RedEnvelopeDetail> findAllByEnvelopeId(Long envelopeId);
}

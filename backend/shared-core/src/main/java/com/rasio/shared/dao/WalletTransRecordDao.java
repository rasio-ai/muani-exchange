package com.rasio.shared.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.WalletTransRecord;

import java.util.List;

public interface WalletTransRecordDao extends BaseDao<WalletTransRecord> {
    List<WalletTransRecord> findTop20ByMemberIdOrderByIdDesc(Long memberId);
}

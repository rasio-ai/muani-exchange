package com.rasio.shared.service;

import com.rasio.shared.dao.WalletTransRecordDao;
import com.rasio.shared.entity.WalletTransRecord;
import com.rasio.shared.service.Base.BaseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class WalletTransRecordService extends BaseService {

    @Autowired
    private WalletTransRecordDao walletTransRecordDao;

    /**
     * Simpan catatan transfer
     * @param record
     * @return
     */
    public WalletTransRecord save(WalletTransRecord record) {
        return walletTransRecordDao.saveAndFlush(record);
    }

    public List<WalletTransRecord> recentForMember(Long memberId) {
        return walletTransRecordDao.findTop20ByMemberIdOrderByIdDesc(memberId);
    }
}

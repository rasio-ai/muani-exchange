package com.rasio.shared.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.dao.ActivityOrderDao;
import com.rasio.shared.entity.Activity;
import com.rasio.shared.entity.ActivityOrder;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.MiningOrder;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.MessageResult;
import com.querydsl.core.types.Predicate;

@Service
public class ActivityOrderService extends BaseService {
    @Autowired
    private LocaleMessageSourceService msService;

	@Autowired
    private ActivityOrderDao activityOrderDao;
	
	@Autowired
	private ActivityService activityService;
	
	@Autowired
    private MemberWalletService walletService;
	
	public ActivityOrder findOne(Long id) {
		return activityOrderDao.findById(id).orElse(null);
	}
	
    public ActivityOrder save(ActivityOrder activity) {
        return activityOrderDao.save(activity);
    }

    public ActivityOrder saveAndFlush(ActivityOrder activity) {
        return activityOrderDao.saveAndFlush(activity);
    }
    
    public ActivityOrder findById(Long id) {
        return activityOrderDao.findById(id).orElse(null);
    }
    
    public Page<ActivityOrder> findAll(Predicate predicate, Pageable pageable){
    	return activityOrderDao.findAll(predicate, pageable);
    }
    
    public Page<ActivityOrder> finaAllByMemberId(Long memberId, int pageNo, int pageSize){
    	Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<ActivityOrder> specification = new Criteria<ActivityOrder>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        
        return activityOrderDao.findAll(specification, pageRequest);
    }

    /**
     * Ambil detail partisipasi berdasarkan ID kegiatan
     * @param activityId
     * @return
     */
	public List<ActivityOrder> findAllByActivityId(Long activityId) {
		return activityOrderDao.getAllByActivityIdEquals(activityId);
	}
	
	/**
	 * Ambil detail partisipasi pengguna berdasarkan ID kegiatan dan ID pengguna
	 * @param memberId
	 * @param activityId
	 * @return
	 */
	public List<ActivityOrder> findAllByActivityIdAndMemberId(Long memberId, Long activityId) {
		return activityOrderDao.getAllByMemberIdAndActivityIdEquals(memberId, activityId);
	}
	@Transactional(rollbackFor = Exception.class)
	public MessageResult saveActivityOrder(Long memberId, ActivityOrder activityOrder) {
		MemberWallet wallet = walletService.findByCoinUnitAndMemberId(activityOrder.getBaseSymbol(), memberId);
		if(wallet.getIsLock().equals(BooleanEnum.IS_TRUE)){
            return MessageResult.error(msService.getMessage("WALLET_LOCKED"));
        }
		// Bekukan aset
        MessageResult result = walletService.freezeBalance(wallet, activityOrder.getTurnover());
        if (result.getCode() != 0) {
            return MessageResult.error(msService.getMessage("UNABLE_TO_LOCK_ASSET"));
        }
        // Perbarui informasi partisipasi Activity
        Activity activity = activityService.findOne(activityOrder.getActivityId());
        if (activity == null) {
        	return MessageResult.error(500, msService.getMessage("ILLEGAL_ACTIVITIES"));
        }
        if(activity.getType() == 3) { // Untuk pembagian berdasarkan kepemilikan aset, perbarui jumlah aset yang dibekukan
        	activity.setFreezeAmount(activity.getFreezeAmount().add(activityOrder.getFreezeAmount()));
        }else if(activity.getType() == 4){ // Untuk pemesanan bebas, perbarui kuantitas yang ditransaksikan
        	activity.setTradedAmount(activity.getTradedAmount().add(activityOrder.getAmount()));
        }else if(activity.getType() == 5){ // Untuk pemesanan mesin penambang, perbarui kuantitas yang ditransaksikan
        	activity.setTradedAmount(activity.getTradedAmount().add(activityOrder.getAmount()));
        }else if(activity.getType() == 6) {
            activity.setTradedAmount(activity.getTradedAmount().add(activityOrder.getAmount()));
        }
        
        // Perbarui progres
        if(activity.getType() == 4 || activity.getType() == 5) {
        	// Progres baru tidak boleh lebih rendah dari progres sebelumnya
        	int newProgress = activity.getTradedAmount().divide(activity.getTotalSupply()).multiply(new BigDecimal(100)).intValue();
        	activity.setProgress(newProgress >= activity.getProgress() ? newProgress : activity.getProgress());
        }
        // Perbarui tabel Activity
        Activity saveResult = activityService.saveAndFlush(activity);
        if(saveResult == null) {
        	return MessageResult.error(500, msService.getMessage("UPDATE_ACTIVITY_FAILED"));
        }
        
        ActivityOrder order = activityOrderDao.saveAndFlush(activityOrder);

        if (order != null) {
            return MessageResult.success("success");
        } else {
            return MessageResult.error(500, "error");
        }
	}
}

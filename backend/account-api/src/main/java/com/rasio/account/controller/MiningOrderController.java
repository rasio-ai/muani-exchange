package com.rasio.account.controller;

import com.rasio.shared.controller.BaseController;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.rasio.shared.entity.MiningOrder;
import com.rasio.shared.entity.MiningOrderDetail;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MiningOrderDetailService;
import com.rasio.shared.service.MiningOrderService;
import com.rasio.shared.util.DateUtil;
import com.rasio.shared.util.MessageResult;

@RestController
@RequestMapping("miningorder")
public class MiningOrderController extends BaseController {
	@Autowired
	private MiningOrderService miningOrderService;
	
	@Autowired
	private MiningOrderDetailService miningOrderDetailService;
	
	/**
	 * Daftar mesin penambangan saya
	 * @param member
	 * @param pageNo
	 * @param pageSize
	 * @return
	 */
	@RequestMapping("my-minings")
    public MessageResult page(@SessionAttribute(SESSION_MEMBER) AuthMember member, @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo, @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
        Assert.notNull(member, "The login timeout!");
    	MessageResult mr = new MessageResult();
        Page<MiningOrder> all = miningOrderService.findAllByMemberIdPage(member.getId(), pageNo, pageSize);
        long currentTime = DateUtil.getCurrentDate().getTime();
        for(int i = 0; i < all.getContent().size(); i++) {
        	// Batas waktu terlampaui
        	if(currentTime > all.getContent().get(i).getEndTime().getTime()) {
        		all.getContent().get(i).setMiningStatus(2); // Sudah berakhir
        	}
        	// Melebihi batas jumlah hari
        	if(all.getContent().get(i).getMiningedDays() >= all.getContent().get(i).getMiningDays()) {
        		all.getContent().get(i).setMiningStatus(2); // Sudah berakhir
        	}
        }
        mr.setCode(0);
        mr.setData(all);
        return mr;
    }
	
	/**
	 * Ambil detail mesin penambangan yang ditentukan
	 * @param member
	 * @param miningId
	 * @return
	 */
	@RequestMapping("my-mining-detail")
    public MessageResult miningDetail(@SessionAttribute(SESSION_MEMBER) AuthMember member, Long miningId) {
        Assert.notNull(member, "The login timeout!");
        Assert.notNull(miningId, "Mesin penambangan tidak ditemukan.");
    	MiningOrder mo = miningOrderService.findOne(miningId);
    	if(mo != null) {
    		if(mo.getMemberId().longValue() != member.getId()) {
    			return error("Anda tidak memiliki akses.");
    		}
    		long currentTime = DateUtil.getCurrentDate().getTime();
    		if(currentTime > mo.getEndTime().getTime()) {
    			mo.setMiningStatus(2);
    		}
    		if(mo.getMiningedDays() >= mo.getMiningDays()) {
    			mo.setMiningStatus(2);
    		}
    		return success(mo);
    	}else {
    		return error("Mesin penambangan tidak ditemukan.");
    	}
    }
	
	/**
	 * Rincian hasil mesin penambangan
	 * @param member
	 * @param miningId
	 * @param pageNo
	 * @param pageSize
	 * @return
	 */
	@RequestMapping("mining-detail")
    public MessageResult miningDetail(@SessionAttribute(SESSION_MEMBER) AuthMember member, 
    								  @RequestParam(value = "miningId", defaultValue = "1") Long miningId,
    								  @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,
    								  @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
        Assert.notNull(member, "The login timeout!");
        Assert.notNull(miningId, "Mesin penambangan tidak ditemukan.");
        MiningOrder mining = miningOrderService.findOne(miningId);
        Assert.notNull(mining, "Mesin penambangan tidak ditemukan.");
        if(mining.getMemberId().longValue() != member.getId()) {
        	return error("Anda tidak memiliki akses.");
        }
        Page<MiningOrderDetail> all = miningOrderDetailService.findAllByMiningOrderId(miningId, pageNo, pageSize);
        return success(all);
    }
}

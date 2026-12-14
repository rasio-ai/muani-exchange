package com.rasio.account.controller;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.dto.MemberBonusDTO;
import com.rasio.shared.service.MemberBonusService;
import com.rasio.shared.util.MessageResult;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * @Description: Ambil data bagi hasil pengguna
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date: create in 11:25 2019/7/3
 * @Modified:
 */
@RestController
@RequestMapping("bonus")
@Slf4j
public class BonusController {
    
    @Autowired
    private MemberBonusService memberBonusService;

    
    
    @RequestMapping(value = "user/page",method = RequestMethod.POST)
    public MessageResult getAllBonusPage(@RequestParam("memberId")long memberId, @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,@RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize){
        log.info("======Pencarian riwayat dividen berdasarkan ID pengguna=======memberID："+memberId);
        JSONObject jsonObject = new JSONObject();
        //Ambil riwayat bagi hasil berdasarkan ID pengguna
        Page<MemberBonusDTO> bonusDTOList = memberBonusService.getBonusByMemberIdPage(memberId,pageNo-1,pageSize);
        jsonObject.put("bonus",bonusDTOList.getContent());
        //Ambil akumulasi bagi hasil berdasarkan ID pengguna
//        WealthInfo wealthInfo = wealthInfoService.getBonusAmountByMemberId(memberId);
        BigDecimal amount = memberBonusService.getBonusAmountByMemberId(memberId);
        jsonObject.put("amount", amount);
        log.info("======Pencarian riwayat dividen berdasarkan ID pengguna=======result："+bonusDTOList);
        MessageResult mr = MessageResult.success("success");
        mr.setData(jsonObject);
        mr.setTotalElement(bonusDTOList.getTotalElements()+"");
        mr.setTotalPage(bonusDTOList.getTotalPages()+"");
        return mr;
        
    }


    @RequestMapping(value = "user/{memberId}",method = RequestMethod.GET)
    public MessageResult getAllBonus(@PathVariable("memberId")long memberId){
        log.info("======Pencarian riwayat dividen berdasarkan ID pengguna=======memberID："+memberId);
        JSONObject jsonObject = new JSONObject();
        //Ambil riwayat bagi hasil berdasarkan ID pengguna
        List<MemberBonusDTO> bonusDTOList = memberBonusService.getBonusByMemberId(memberId);
        jsonObject.put("bonus",bonusDTOList);
        //Ambil akumulasi bagi hasil berdasarkan ID pengguna
//        WealthInfo wealthInfo = wealthInfoService.getBonusAmountByMemberId(memberId);
//        BigDecimal bounsAmount =  wealthInfo==null?BigDecimal.valueOf(0):wealthInfo.getBonusAmount();
        BigDecimal amount = memberBonusService.getBonusAmountByMemberId(memberId);
        jsonObject.put("amount", amount);
        log.info("======Pencarian riwayat dividen berdasarkan ID pengguna=======result："+bonusDTOList);
        MessageResult mr = MessageResult.success("success");
        mr.setData(jsonObject);
        return mr;

    }
}

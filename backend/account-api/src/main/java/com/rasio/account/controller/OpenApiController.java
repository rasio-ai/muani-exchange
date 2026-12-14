package com.rasio.account.controller;

import com.rasio.shared.controller.BaseController;

import com.rasio.shared.constant.SysConstant;
import com.rasio.shared.entity.MemberApiKey;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MemberApiKeyService;
import com.rasio.shared.util.GeneratorUtil;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.util.RedisUtil;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;

import java.util.Calendar;
import java.util.Date;
import java.util.List;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

/**
 * @description: OpenApiController
 * @author: tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @create: 2020/05/07 10:33
 */
@Slf4j
@RestController
@RequestMapping("open")
public class OpenApiController extends BaseController {

    @Autowired
    private MemberApiKeyService memberApiKeyService;

    @Autowired
    private RedisUtil redisUtil ;

    /**
     * Ambil ApiKey
     * @param member
     * @return
     */
    @RequestMapping(value = "get_key",method = RequestMethod.GET)
    public MessageResult queryApiKey(@SessionAttribute(SESSION_MEMBER) AuthMember member){
        List<MemberApiKey> result = memberApiKeyService.findAllByMemberId(member.getId());
        return success(result);
    }


    /**
     * Tambahkan api-key
     * @param member
     * @param memberApiKey
     * @return
     */
    @RequestMapping(value = "api/save",method = RequestMethod.POST)
    public MessageResult saveApiKey(@SessionAttribute(SESSION_MEMBER) AuthMember member,MemberApiKey memberApiKey){
        log.info("-------Tambah API-key:"+ JSONObject.toJSONString(memberApiKey));
        String code = memberApiKey.getCode();
        Assert.isTrue(StringUtils.isNotEmpty(code),"Masukkan kode verifikasi.");
        Object cacheCode = redisUtil.get(SysConstant.API_BIND_CODE_PREFIX+member.getMobilePhone());
        if(cacheCode == null){
            return MessageResult.error("Kode verifikasi sudah kedaluwarsa.");
        }
        if(!code.equalsIgnoreCase(cacheCode.toString())){
            return MessageResult.error("Kode verifikasi salah.");
        }
        List<MemberApiKey> all = memberApiKeyService.findAllByMemberId(member.getId());
        if (all.isEmpty() || all.size()<5){
            memberApiKey.setId(null);
            if (StringUtils.isBlank(memberApiKey.getBindIp())){
                //Jika tidak terikat ke alamat IP, kedaluwarsa setelah 90 hari secara default
                Calendar calendar = Calendar.getInstance();
                calendar.add(Calendar.DAY_OF_MONTH,90);
                memberApiKey.setExpireTime(calendar.getTime());
            }
            memberApiKey.setApiName(member.getId()+"");
            memberApiKey.setApiKey(GeneratorUtil.getUUID());
            String secret = GeneratorUtil.getUUID();
            memberApiKey.setSecretKey(secret);
            memberApiKey.setMemberId(member.getId());
            memberApiKey.setCreateTime(new Date());
            memberApiKeyService.save(memberApiKey);
            return success("Kunci API berhasil dibuat.",secret);
        }else {
            return error("Jumlah kunci API melebihi batas maksimum.");
        }
    }


    /**
     * Ubah API-key
     * @param member
     * @param memberApiKey
     * @return
     */
    @RequestMapping(value = "api/update",method = RequestMethod.POST)
    public MessageResult updateApiKey(@SessionAttribute(SESSION_MEMBER) AuthMember member,MemberApiKey memberApiKey){
        log.info("-------Ubah API-key:"+ JSONObject.toJSONString(memberApiKey));
        if (memberApiKey.getId() != null){
            MemberApiKey findMemberApiKey = memberApiKeyService.findByMemberIdAndId(member.getId(),memberApiKey
                    .getId());
            if (findMemberApiKey != null){
                if (!memberApiKey.getRemark().equals(findMemberApiKey.getRemark())){
                    findMemberApiKey.setRemark(memberApiKey.getRemark());
                }
                if (StringUtils.isNotEmpty(memberApiKey.getBindIp())){
                    findMemberApiKey.setBindIp(memberApiKey.getBindIp());
                }else {
                    findMemberApiKey.setBindIp(null);
                }

                memberApiKeyService.save(findMemberApiKey);
                return success("Kunci API berhasil diperbarui.");
            }else {
                return error("Kunci API tidak ditemukan.");

            }
        }else {
            return error("Kunci API tidak ditemukan.");
        }

    }


    /**
     * Hapus API-key
     * @param member
     * @param id
     * @return
     */
    @RequestMapping(value = "api/del/{id}",method = RequestMethod.GET)
    public MessageResult updateApiKey(@SessionAttribute(SESSION_MEMBER) AuthMember member, @PathVariable("id")Long id){
        log.info("------Hapus api-key：memberId={},id={}",member.getId(),id);
        memberApiKeyService.del(id);
        return success("Kunci API berhasil dihapus.");
    }

}

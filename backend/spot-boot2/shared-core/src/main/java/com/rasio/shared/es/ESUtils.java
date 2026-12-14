package com.rasio.shared.es;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.config.ESConfig;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.util.DateUtil;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Slf4j
@Component
public class ESUtils {

    @Autowired
    private ESConfig esConfig;

    @Autowired
    private ESClient esClient;

    /**
     * Tambahkan data ke Elasticsearch
     * @param param  Satu objek JSON
     * @return
     */
    public  boolean save(JSONObject param) {


        String endPoint = esConfig.getEsMineIndex()+"/"+esConfig.getEsMineType();
        log.info("====endPoint====="+endPoint);
        JSONObject jsonObject =esClient.getClient("POST",endPoint,param);
        log.info("=======Hasil penyimpanan ES:"+jsonObject);
        if (jsonObject != null){
            return true;
        }
        return false;
    }

    /**
     * Cari data di Elasticsearch
     * @param param
     * @return
     */
    public JSONObject query (JSONObject param){

        String endPoint = esConfig.getEsMineIndex()+"/"+esConfig.getEsMineType()+"/"+"_search";
        JSONObject jsonObject = esClient.getClient("POST",endPoint,param);
        log.info("=======Hasil kueri ES:"+jsonObject);
        if (jsonObject != null){
            return jsonObject;
        }
        return null;
    }

    /**
     * Simpan data apa saja ke ES
     * @param param Parameter
     * @param esIndex Nama basis data
     * @param esType Nama tabel
     * @return
     */
    public  boolean saveForAnyOne(JSONObject param ,String esIndex,String esType){
        String endPoint = esIndex+"/"+esType;
        log.info(">>>>>>endPoint>>>>>"+endPoint);
        JSONObject jsonObject =esClient.getClient("POST",endPoint,param);
        log.info("=======Hasil penyimpanan ES:"+jsonObject);
        if (jsonObject != null){
            return true;
        }
        return false;
    }


    /**
     * Cari data apa saja di ES
     * @param param Parameter masukan
     * @param esIndex Nama basis data ES
     * @param esType Nama tabel ES
     * @return
     */
    public JSONObject queryForAnyOne(JSONObject param,String esIndex,String esType){
        String endPoint = esIndex+"/"+esType+"/_search";
        JSONObject jsonObject = esClient.getClient("POST",endPoint,param);
        if (jsonObject != null){
            return jsonObject;
        }
        return null;
    }

    public boolean saveMemberTransaction(MemberTransaction memberTransaction,String esIndex,String esType){
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("id",memberTransaction.getId());
        jsonObject.put("address",memberTransaction.getAddress());
        jsonObject.put("amount",memberTransaction.getAmount());
        jsonObject.put("create_time",DateUtil.dateToString(memberTransaction.getCreateTime()));
        jsonObject.put("fee",memberTransaction.getFee());
        jsonObject.put("flag",memberTransaction.getFlag());
        jsonObject.put("member_id",memberTransaction.getMemberId());
        jsonObject.put("symbol",memberTransaction.getSymbol());
        jsonObject.put("type",TransactionType.parseOrdinal(memberTransaction.getType()));
        jsonObject.put("real_fee",new BigDecimal(memberTransaction.getRealFee()));
        jsonObject.put("discount_fee",new BigDecimal(memberTransaction.getDiscountFee()));
        log.info("===Menyimpan data ke ES==="+jsonObject);
        boolean result = saveForAnyOne(jsonObject,esIndex,esType);
        if (result == true){
            return true;
        }
        return false;
    }


}
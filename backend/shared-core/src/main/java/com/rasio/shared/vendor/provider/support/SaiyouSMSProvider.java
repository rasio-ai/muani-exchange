package com.rasio.shared.vendor.provider.support;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.dto.SmsDTO;
import com.rasio.shared.moduyun.SmsSingleSender;
import com.rasio.shared.moduyun.SmsSingleSenderResult;
import com.rasio.shared.service.SmsService;
import com.rasio.shared.util.HttpSend;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.vendor.provider.SMSProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Map;

@Slf4j
public class SaiyouSMSProvider implements SMSProvider {
    private String username; // appID
    private String password; // signature
    private String sign; // sign
    private String gateway; // gateway

    @Autowired
    private SmsService smsService;

    public SaiyouSMSProvider(String username, String password, String sign, String gateway) {
        this.username = username;
        this.password = password;
        this.sign = sign;
        this.gateway = gateway;
    }

    public static String getName() {
        return "saiyou";
    }

    @Override
    public MessageResult sendSingleMessage(String mobile, String content) throws Exception {
        SmsDTO smsDTO = smsService.getByStatus();
        if("saiyou".equals(smsDTO.getSmsName())){
            return sendMessage(mobile,content,smsDTO);
        }
        return null;
    }

    @Override
    public MessageResult sendMessageByTempId(String mobile, String content, String templateId) throws Exception {
        return null;
    }

    public MessageResult sendMessage(String mobile, String content,SmsDTO smsDTO) throws Exception{

//        Map<String, String> params = new HashMap<String, String>();
//        params.put("appid", username);
//        params.put("to", mobile);
//        String smsContent = "【" + this.sign + "】Kode verifikasi Anda adalah " + content + ", berlaku selama sepuluh menit. Abaikan jika Anda tidak melakukan tindakan ini.";
//        params.put("content", smsContent);
//        params.put("signature", password);
//        log.info("SMS Yunyou====", params.toString());
//        String returnStr= HttpSend.post(gateway, params);
//        log.info("result = {}", returnStr);
//        return parseResult(returnStr);
        SmsSingleSender singleSender = new SmsSingleSender(username, password);
        SmsSingleSenderResult singleSenderResult;
        String smsContent = "【" + this.sign + "】Kode: " + content + ". Berlaku sepuluh menit. Abaikan jika bukan Anda.";
        singleSenderResult = singleSender.send(0, "86", mobile, smsContent, "", "");

        MessageResult mr = new MessageResult(500, "Terjadi kesalahan sistem");
        if(singleSenderResult.result == 0) {
            mr.setCode(0);
            mr.setMessage("SMS berhasil dikirim!");
        }else{
            mr.setCode(1);
            mr.setMessage("SMS gagal dikirim. Silakan hubungi dukungan platform.");
        }
        return mr;
    }

    private MessageResult parseResult(String result) {
        // Format parameter respons:
        // {
        //    "status":"success"
        //    "send_id":"093c0a7df143c087d6cba9cdf0cf3738"
        //    "fee":1,
        //    "sms_credits":14197
        //}
        JSONObject jsonObject = JSONObject.parseObject(result);

        MessageResult mr = new MessageResult(500, "Terjadi kesalahan sistem");
        if(jsonObject.getString("status").equals("success")) {
            mr.setCode(0);
            mr.setMessage("SMS berhasil dikirim!");
        }else{
            mr.setCode(1);
            mr.setMessage("SMS gagal dikirim. Silakan hubungi dukungan platform.");
        }
        return mr;
    }

    /**
     * Konversi pengodean nilai kembalian ke UTF-8.
     * @param is
     * @return
     */
    public String convertStreamToString(InputStream is) {
        StringBuilder sb1 = new StringBuilder();
        byte[] bytes = new byte[4096];
        int size = 0;

        try {
            while ((size = is.read(bytes)) > 0) {
                String str = new String(bytes, 0, size, "UTF-8");
                sb1.append(str);
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                is.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return sb1.toString();
    }

    @Override
    public MessageResult sendCustomMessage(String mobile, String content) throws Exception {

        Map<String, String> params = new HashMap<String, String>();
        params.put("appid", username);
        params.put("to", mobile);
        String smsContent = "【" + this.sign + "】" + content;
        params.put("content", smsContent);
        params.put("signature", password);
        log.info("SMS Yunyou====", params.toString());
        String returnStr= HttpSend.post(gateway, params);
        log.info("result = {}", returnStr);
        return parseResult(returnStr);
    }
}

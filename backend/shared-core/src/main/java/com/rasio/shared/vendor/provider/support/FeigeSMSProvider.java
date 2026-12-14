package com.rasio.shared.vendor.provider.support;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.vendor.provider.SMSProvider;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpEntity;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.dom4j.DocumentException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * @author sulinxin
 */
@Slf4j
@AllArgsConstructor
public class FeigeSMSProvider implements SMSProvider {


    private String sign;
    private String username;
    private String password;
    /**
     * Kirim satu pesan SMS.
     *
     * @param mobile  Nomor ponsel
     * @param content Isi SMS
     * @return
     * @throws Exception
     */
    @Override
    public MessageResult sendSingleMessage(String mobile, String content) throws Exception {

            CloseableHttpClient client = null;
            CloseableHttpResponse response = null;
            try {
                List<BasicNameValuePair> formparams = new ArrayList<>();
                formparams.add(new BasicNameValuePair("Account",username));
                formparams.add(new BasicNameValuePair("Pwd",password));
                formparams.add(new BasicNameValuePair("Content",content));
                formparams.add(new BasicNameValuePair("Mobile",mobile));
                formparams.add(new BasicNameValuePair("SignId","ǩ��id"));

                HttpPost httpPost = new HttpPost("http://api.feige.ee/SmsService/Send");
                httpPost.setEntity(new UrlEncodedFormEntity(formparams,"UTF-8"));
                client = HttpClients.createDefault();
                response = client.execute(httpPost);
                HttpEntity entity = response.getEntity();
                String result = EntityUtils.toString(entity);
                System.out.println(result);
            } finally {
                if (response != null) {
                    response.close();
                }
                if (client != null) {
                    client.close();
                }
            }
        return null;
    }

    /**
     * Kirim satu pesan SMS.
     *
     * @param mobile     Nomor ponsel
     * @param content    Isi SMS
     * @param templateId
     * @return
     * @throws Exception
     */
    @Override
    public MessageResult sendMessageByTempId(String mobile, String content, String templateId) throws Exception {
        return null;
    }

    /**
     * Kirim SMS dengan isi khusus.
     *
     * @param mobile
     * @param content
     * @return
     * @throws Exception
     */
    @Override
    public MessageResult sendCustomMessage(String mobile, String content) throws Exception {
        return null;
    }

    /**
     * Kirim kode verifikasi melalui SMS.
     *
     * @param mobile     Nomor ponsel
     * @param verifyCode Kode verifikasi
     * @return
     * @throws Exception
     */
    @Override
    public MessageResult sendVerifyMessage(String mobile, String verifyCode) throws Exception {
        String content = formatVerifyCode(verifyCode);
        return sendSingleMessage(mobile, content);
    }

    /**
     * Ambil format pesan kode verifikasi.
     *
     * @param code
     * @return
     */
    @Override
    public String formatVerifyCode(String code) {
        return String.format("【%s】Kode verifikasi: %s. Berlaku 10 menit. Jangan bagikan.", sign, code);
    }

    /**
     * Kirim SMS internasional.
     *
     * @param content
     * @param phone
     * @return
     */
    @Override
    public MessageResult sendInternationalMessage(String content, String phone) throws IOException, DocumentException {
        CloseableHttpClient client = null;
        CloseableHttpResponse response = null;
        List<BasicNameValuePair> formparams = new ArrayList<>();
        formparams.add(new BasicNameValuePair("apikey",username));
        formparams.add(new BasicNameValuePair("secret",password));
        formparams.add(new BasicNameValuePair("content",content));
        formparams.add(new BasicNameValuePair("mobile",phone));
        formparams.add(new BasicNameValuePair("template_id","100049"));

        HttpPost httpPost = new HttpPost("https://api.4321.sh/inter/send");
        httpPost.setEntity(new UrlEncodedFormEntity(formparams,"UTF-8"));
        client = HttpClients.createDefault();
        response = client.execute(httpPost);
        HttpEntity entity = response.getEntity();
        String result = EntityUtils.toString(entity);
        JSONObject jsonObject = JSONObject.parseObject(result);
        Integer code = jsonObject.getInteger("code");
        String message = jsonObject.getString("msg");
        MessageResult messageResult = MessageResult.success();
        if (code != 0) {
            messageResult.setCode(500);
        }
        messageResult.setMessage(message);
        return messageResult;
    }


}

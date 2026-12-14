package com.rasio.account.controller;

import com.alibaba.fastjson.JSONObject;
import com.rasio.account.config.GeetestConfig;
import com.rasio.shared.controller.BaseController;
import com.rasio.account.system.GeetestLib;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.HttpException;
import org.apache.commons.httpclient.MultiThreadedHttpConnectionManager;
import org.apache.commons.httpclient.methods.GetMethod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.HashMap;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 23 Februari 2020
 */
@RestController
@Slf4j
public class GeetestController extends BaseController {

    @Autowired
    private GeetestLib gtSdk;
    @Value("${water.proof.app.id}")
    private  String appId;
    @Value("${water.proof.app.secret.key}")
    private  String appSecretKey ;
    private static final String url = "https://ssl.captcha.qq.com/ticket/verify";

    private static MultiThreadedHttpConnectionManager connectionManager = null;

    private static int connectionTimeOut = 15000;

    private static int socketTimeOut = 15000;

    private static int maxConnectionPerHost = 500;

    private static int maxTotalConnections = 500;

    private static HttpClient client;


    static {
        connectionManager = new MultiThreadedHttpConnectionManager();
        connectionManager.getParams().setConnectionTimeout(connectionTimeOut);
        connectionManager.getParams().setSoTimeout(socketTimeOut);
        connectionManager.getParams().setDefaultMaxConnectionsPerHost(maxConnectionPerHost);
        connectionManager.getParams().setMaxTotalConnections(maxTotalConnections);
        client = new HttpClient(connectionManager);
    }

    @RequestMapping(value = "/start/captcha")
    public String startCaptcha(HttpServletRequest request) {
        String resStr = "{}";
        String userid = "spark";
        //Parameter khusus, opsional
        HashMap<String, String> param = new HashMap<String, String>();
        String ip = getRemoteIp(request);
        param.put("user_id", userid); //ID pengguna situs
        param.put("client_type", "web"); //web: browser di komputer; h5: browser di ponsel, termasuk web_view yang sepenuhnya tertanam dalam aplikasi seluler; native: integrasi SDK native ke dalam aplikasi
        param.put("ip_address", ip); //Kirim alamat IP yang disertakan dalam permintaan verifikasi pengguna
        //Jalankan praproses verifikasi
        int gtServerStatus = gtSdk.preProcess(param);
        //Simpan status server dalam sesi
        request.getSession().setAttribute(gtSdk.gtServerStatusSessionKey, gtServerStatus);
        //Simpan userid dalam sesi
        request.getSession().setAttribute("userid", userid);
        resStr = gtSdk.getResponseStr();
        return resStr;
    }

    public  Boolean  watherProof( String ticket,  String randStr, String ip) throws Exception {
        String response = null;
        GetMethod getMethod = null;
        Boolean responseBool = false;
        try {
            log.info("watherProof>>>>>start>>>ip>>>" + ip);
            StringBuilder sb = new StringBuilder();
            sb.append(url).append("?aid=").append(appId)
                    .append("&AppSecretKey=").append(appSecretKey)
                    .append("&Ticket=").append(ticket).
                    append("&Randstr=").append(randStr).
                    append("&UserIP=").append(ip);
            getMethod = new GetMethod(sb.toString());
            int code = client.executeMethod(getMethod);
            if (code == 200) {
                response = getMethod.getResponseBodyAsString();
            } else {
                log.info("Kode status respons>>>>>>" + code);
            }
        } catch (HttpException e) {
            log.info("Terjadi kesalahan fatal. Protokol mungkin tidak sesuai atau isi respons bermasalah", e);
        } catch (IOException e) {
            log.error("Terjadi kesalahan jaringan", e);
        } finally {
            if (getMethod != null) {
                getMethod.releaseConnection();
                getMethod = null;
            }
        }
        log.info(">>>>>>>>Respons pengiriman hasil verifikasi>>>>>>"+response);
        if(!StringUtils.isEmpty(response)){
            JSONObject responseJson = JSONObject.parseObject(response);
            String code = responseJson.getString("response");
            if("1".equals(code)){
                responseBool = true ;
            }
        }
        return  responseBool;
    }
}

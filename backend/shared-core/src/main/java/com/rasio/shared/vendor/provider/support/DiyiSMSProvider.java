package com.rasio.shared.vendor.provider.support;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

import org.apache.commons.httpclient.DefaultHttpMethodRetryHandler;
import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.NameValuePair;
import org.apache.commons.httpclient.methods.PostMethod;
import org.apache.commons.httpclient.params.HttpMethodParams;
import org.springframework.beans.factory.annotation.Autowired;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.dto.SmsDTO;
import com.rasio.shared.service.SmsService;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.vendor.provider.SMSProvider;

import lombok.extern.slf4j.Slf4j;

/**
 * Antarmuka SMS Diyi Xinxi (http://www.1xinxi.cn)
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 *
 */
@Slf4j
public class DiyiSMSProvider implements SMSProvider {
    private String username;
    private String password;
    private String sign;
    
    @Autowired
    private SmsService smsService;

    public DiyiSMSProvider(String username, String password, String sign) {
    	this.username = username;
    	this.password = password;
    	this.sign = sign;
    }
    
    public static String getName() {
        return "diyi";
    }
    
	@Override
	public MessageResult sendSingleMessage(String mobile, String content) throws Exception {
		SmsDTO smsDTO = smsService.getByStatus();
        if("diyi".equals(smsDTO.getSmsName())){
        	return sendMessage(mobile,content,smsDTO);
        }
        return null;
	}

	@Override
	public MessageResult sendMessageByTempId(String mobile, String content, String templateId) throws Exception {
		return null;
	}

	public MessageResult sendMessage(String mobile, String content,SmsDTO smsDTO) throws Exception{
        log.info("sms content={}", content);
        StringBuffer sb = new StringBuffer("http://sms.1xinxi.cn/asmx/smsservice.aspx?");

		sb.append("name="+this.username);
		sb.append("&pwd="+this.password);
		sb.append("&mobile="+mobile);
		sb.append("&content="+URLEncoder.encode("Kode: " + content + ". Berlaku sepuluh menit. Abaikan jika bukan Anda.","UTF-8"));
		sb.append("&stime=");
		sb.append("&sign="+URLEncoder.encode(this.sign,"UTF-8"));
		sb.append("&type=pt&extno=");
		// Buat objek URL.
		//String temp = new String(sb.toString().getBytes("GBK"),"UTF-8");
		URL url = new URL(sb.toString());

		// Buka koneksi URL.
		HttpURLConnection connection = (HttpURLConnection) url.openConnection();

		// Atur metode permintaan URL ke ‘post’.
		connection.setRequestMethod("POST");

		// Kirim.
		InputStream is =url.openStream();

		//Konversi nilai kembalian (‘0,2019062814515653465244228,0,1,0,Berhasil dikirim’).
		String returnStr = convertStreamToString(is);
		
		log.info(" mobile : " + mobile + "content : " + content);
		log.info("send result: "+returnStr);
		
		return parseResult(returnStr);
    }
	
    private MessageResult parseResult(String result) {
        //Contoh respons: {"code":"0","msg":"SUCCESS","smUuid":"18863_1_0_15738776414_1_XaOQ74O_1"}
        String[] resArr = result.split(",");
        MessageResult mr = new MessageResult(500, "Terjadi kesalahan sistem");
        mr.setCode(Integer.parseInt(resArr[0]));
        mr.setMessage(resArr[5]);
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
		log.info("sms content={}", content);
        StringBuffer sb = new StringBuffer("http://sms.1xinxi.cn/asmx/smsservice.aspx?");

		sb.append("name="+this.username);
		sb.append("&pwd="+this.password);
		sb.append("&mobile="+mobile);
		sb.append("&content="+URLEncoder.encode(content,"UTF-8"));
		sb.append("&stime=");
		sb.append("&sign="+URLEncoder.encode(this.sign,"UTF-8"));
		sb.append("&type=pt&extno=");
		// Buat objek URL.
		//String temp = new String(sb.toString().getBytes("GBK"),"UTF-8");
		URL url = new URL(sb.toString());

		// Buka koneksi URL.
		HttpURLConnection connection = (HttpURLConnection) url.openConnection();

		// Atur metode permintaan URL ke ‘post’.
		connection.setRequestMethod("POST");

		// Kirim.
		InputStream is =url.openStream();

		//Konversi nilai kembalian (‘0,2019062814515653465244228,0,1,0,Berhasil dikirim’).
		String returnStr = convertStreamToString(is);
		
		log.info(" mobile : " + mobile + "content : " + content);
		log.info("send result: "+returnStr);
		
		return parseResult(returnStr);
	}
}

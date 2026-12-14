package com.rasio.shared.moduyun;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;

// Unduh dan kompilasi sendiri pustaka pihak ketiga org.json, atau unduh versi JDK 1.7 dari tautan di bawah.
// http://share.weiyun.com/630a8c65e9fd497f3687b3546d0b839e
import org.json.JSONObject;
 
public class SmsSingleSender {
	String accesskey;
	String secretkey;
	//Mendukung kedua protokol, HTTP dan HTTPS. Gunakan yang sesuai kebutuhan.

 
	SmsSenderUtil util = new SmsSenderUtil();

	public SmsSingleSender(String accesskey, String secretkey) throws Exception {
		this.accesskey = accesskey;
		this.secretkey = secretkey;
	}

	/**
	 * Antarmuka pengiriman SMS biasa ke satu penerima dengan isi yang ditentukan secara eksplisit. Jika ada beberapa tanda tangan, cantumkan tanda tangan dalam tanda 【】 di isi pesan; jika tidak, sistem memakai tanda tangan bawaan.
	 * @param type Jenis SMS: 0 untuk SMS biasa, 1 untuk SMS pemasaran
	 * @param nationCode Kode negara, misalnya 86 untuk Tiongkok
	 * @param phoneNumber Nomor ponsel tanpa kode negara
	 * @param msg Isi pesan harus sesuai dengan format templat yang diajukan; jika tidak, sistem mengembalikan kesalahan.
	 * @param extend Kode ekstensi, boleh dikosongkan
	 * @param ext Parameter yang dikembalikan server tanpa perubahan; boleh dikosongkan
	 * @return {@link}SmsSingleSenderResult
	 * @throws Exception
	 */
	public SmsSingleSenderResult send(
			int type,
			String nationCode,
			String phoneNumber,
			String msg,
			String extend,
			String ext) throws Exception {
/*
Isi permintaan
{
    "tel": {
        "nationcode": "86", 
        "mobile": "13788888888"
    },
    "type": 0, 
    "msg": "Kode verifikasi Anda adalah 1234", 
    "sig": "fdba654e05bc0d15796713a1a1a2318c", 
    "time": 1479888540,
    "extend": "",
    "ext": ""
}
Isi respons
{
    "result": 0,
    "errmsg": "OK", 
    "ext": "", 
    "sid": "xxxxxxx", 
    "fee": 1
}
*/
		// Validasi tipe pada parameter type
		if (0 != type && 1 != type) {
			throw new Exception("type " + type + " error");
		}
		if (null == extend) {
			extend = "";
		}		
		if (null == ext) {
			ext = "";
		}

		// Susun isi permintaan POST sesuai protokol
        long random = util.getRandom();
        long curTime = System.currentTimeMillis()/1000;
        String url = "https://live.moduyun.com/sms/v1/sendsinglesms";
		JSONObject data = new JSONObject();

        JSONObject tel = new JSONObject();
        tel.put("nationcode", nationCode);
        tel.put("mobile", phoneNumber);

        data.put("type", type);
        data.put("msg", msg);
        data.put("sig", util.strToHash(String.format(
        		"secretkey=%s&random=%d&time=%d&mobile=%s",
        		secretkey, random, curTime, phoneNumber)));
        data.put("tel", tel);
        data.put("time", curTime);
        data.put("extend", extend);
        data.put("ext", ext);

        // Harus sama dengan nilai random di atas
		String wholeUrl = String.format("%s?accesskey=%s&random=%d", url, accesskey, random);
        HttpURLConnection conn = util.getPostHttpConn(wholeUrl);

        OutputStreamWriter wr = new OutputStreamWriter(conn.getOutputStream(), "utf-8");
        wr.write(data.toString());
        wr.flush();
        
        System.out.println(data.toString());

        // Tampilkan isi yang dikembalikan oleh permintaan POST
        StringBuilder sb = new StringBuilder();
        int httpRspCode = conn.getResponseCode();
        SmsSingleSenderResult result;
        if (httpRspCode == HttpURLConnection.HTTP_OK) {
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "utf-8"));
            String line = null;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            System.out.println(sb.toString());
            JSONObject json = new JSONObject(sb.toString());
            result = util.jsonToSmsSingleSenderResult(json);
        } else {
        	result = new SmsSingleSenderResult();
        	result.result = httpRspCode;
        	result.errMsg = "http error " + httpRspCode + " " + conn.getResponseMessage();
        }
        
        return result;
	}

	/**
	 * Kirim ke satu penerima dengan templat yang ditentukan
	 * @param nationcode Kode negara, misalnya 86 untuk Tiongkok
	 * @param phoneNumber Nomor ponsel tanpa kode negara
	 * @param templateId Isi pesan
	 * @param params Daftar parameter templat; misalnya, templat {1}...{2}...{3} memerlukan tiga parameter
	 * @param signId Tanda tangan; jika dikosongkan, sistem akan memakai tanda tangan bawaan
	 * @param ext Kode ekstensi, boleh dikosongkan
	 * @param ext Parameter yang dikembalikan server tanpa perubahan; boleh dikosongkan
	 * @return {@link}SmsSingleSenderResult
	 * @throws Exception
	 */
    public SmsSingleSenderResult sendWithParam(
            int type,
            String nationcode,
            String phoneNumber,
            String signId,
            String templateId,
            List<String> params,
            String ext) throws Exception {

        if (null == ext) {
            ext = "";
        }

        // Susun isi permintaan POST sesuai protokol
        long random = util.getRandom();
        long curTime = System.currentTimeMillis()/1000;
        String url = "https://live.moduyun.com/sms/v2/sendsinglesms";
        JSONObject data = new JSONObject();

        JSONObject tel = new JSONObject();
        tel.put("nationcode", nationcode);
        tel.put("mobile", phoneNumber);

        data.put("signId", signId);
        data.put("templateId", templateId);
        data.put("type", type);
        if(params!=null&&params.size()>0) {
            data.put("params", util.smsParamsToJSONArray(params));
        }

        data.put("sig", util.strToHash(String.format(
                "secretkey=%s&random=%d&time=%d&mobile=%s",
                secretkey, random, curTime, phoneNumber)));
        data.put("tel", tel);
        data.put("time", curTime);
        data.put("ext", ext);

        // Harus sama dengan nilai random di atas
        String wholeUrl = String.format("%s?accesskey=%s&random=%d", url, accesskey, random);
        HttpURLConnection conn = util.getPostHttpConn(wholeUrl);

        OutputStreamWriter wr = new OutputStreamWriter(conn.getOutputStream(), "utf-8");
        System.out.println(data.toString());
        wr.write(data.toString());
        wr.flush();

        System.out.println(data.toString());

        // Tampilkan isi yang dikembalikan oleh permintaan POST
        StringBuilder sb = new StringBuilder();
        int httpRspCode = conn.getResponseCode();
        SmsSingleSenderResult result;
        if (httpRspCode == HttpURLConnection.HTTP_OK) {
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "utf-8"));
            String line = null;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            System.out.println(sb.toString());
            JSONObject json = new JSONObject(sb.toString());
            result = util.jsonToSmsSingleSenderResult(json);
        } else {
            result = new SmsSingleSenderResult();
            result.result = httpRspCode;
            result.errMsg = "http error " + httpRspCode + " " + conn.getResponseMessage();
        }

        return result;
    }
}

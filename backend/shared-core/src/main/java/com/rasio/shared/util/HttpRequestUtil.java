package com.rasio.shared.util;


import org.apache.commons.httpclient.HttpClient;
import org.apache.commons.httpclient.HttpException;
import org.apache.commons.httpclient.HttpStatus;
import org.apache.commons.httpclient.MultiThreadedHttpConnectionManager;
import org.apache.commons.httpclient.methods.GetMethod;
import org.apache.commons.httpclient.methods.PostMethod;
import org.apache.commons.httpclient.methods.RequestEntity;
import org.apache.commons.httpclient.methods.StringRequestEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * @ClassName: HttpRequestUtil
 * @Description: Kelas utilitas untuk permintaan HTTP.
 */
public class HttpRequestUtil {

    private static final Logger logger = LoggerFactory.getLogger(HttpRequestUtil.class);

    public static final String UTF8 = "UTF-8";

    private static final String URL_PARAM_CONNECT_FLAG = "&";

    private static final String EMPTY = "";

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

    /**
     * Kirim data formulir dengan metode POST.
     *
     * @param url
     * @param busiParams Parameter bisnis
     * @param headParams Parameter header permintaan
     */
    public static String URLPost(String url, Map<String, Object> busiParams, Map<String, Object> headParams) {
        String response = EMPTY;
        PostMethod postMethod = null;
        try {
            postMethod = new PostMethod(url);
            // Masukkan header formulir ke postMethod.
            Set<String> headKeySet = headParams.keySet();
            for (String key : headKeySet) {
                Object value = headParams.get(key);
                postMethod.setRequestHeader(key, String.valueOf(value));
            }
            // Masukkan nilai formulir ke postMethod.
            Set<String> keySet = busiParams.keySet();
            for (String key : keySet) {
                Object value = busiParams.get(key);
                postMethod.addParameter(key, String.valueOf(value));
            }
            // Jalankan postMethod.
            int statusCode = client.executeMethod(postMethod);
            if (statusCode == HttpStatus.SC_OK) {
                response = postMethod.getResponseBodyAsString();
            } else {
                logger.error("Kode status respons=" + postMethod.getStatusCode());
            }
        } catch (HttpException e) {
            logger.error("Terjadi kesalahan fatal. Protokol mungkin tidak sesuai atau isi respons bermasalah", e);
        } catch (IOException e) {
            logger.error("Terjadi kesalahan jaringan", e);
        } finally {
            if (postMethod != null) {
                postMethod.releaseConnection();
                postMethod = null;
            }
        }
        return response;
    }

    public static String URLPostForException(String url, Map<String, Object> busiParams, Map<String, Object>
            headParams) throws Exception{
        String response = EMPTY;
        PostMethod postMethod = null;
        try {
            postMethod = new PostMethod(url);
            // Masukkan header formulir ke postMethod.
            Set<String> headKeySet = headParams.keySet();
            for (String key : headKeySet) {
                Object value = headParams.get(key);
                postMethod.setRequestHeader(key, String.valueOf(value));
            }
            // Masukkan nilai formulir ke postMethod.
            Set<String> keySet = busiParams.keySet();
            for (String key : keySet) {
                Object value = busiParams.get(key);
                postMethod.addParameter(key, String.valueOf(value));
            }
            // Jalankan postMethod.
            int statusCode = client.executeMethod(postMethod);
            if (statusCode == HttpStatus.SC_OK) {
                response = postMethod.getResponseBodyAsString();
            } else {
                logger.error("Kode status respons=" + postMethod.getStatusCode());
                throw new Exception("Kode status respons tidak sesuai");
            }
        } finally {
            if (postMethod != null) {
                postMethod.releaseConnection();
                postMethod = null;
            }
        }
        return response;
    }
    /**
     * Kirim data JSON dengan metode POST.
     *
     * @param url
     * @param busiParams Parameter bisnis
     * @param headParams Parameter header permintaan
     */
    public static String URLPostJSONParams(String url, String busiParams, Map<String, Object> headParams) {
        logger.info("URLPostJSONParams>>>url>>>" + url + ">>>busiParams>>>" + busiParams + ">>>headParams>>>" +
				headParams);
        String response = EMPTY;
        PostMethod postMethod = null;
        try {
            postMethod = new PostMethod(url);
            // Masukkan header formulir ke postMethod.
            if (headParams != null && !headParams.isEmpty()) {
                Set<String> headKeySet = headParams.keySet();
                for (String key : headKeySet) {
                    Object value = headParams.get(key);
                    postMethod.setRequestHeader(key, String.valueOf(value));
                }
            }
            RequestEntity se = new StringRequestEntity(busiParams, "application/json", UTF8);
            postMethod.setRequestEntity(se);
            // Jalankan postMethod.
            int statusCode = client.executeMethod(postMethod);
            if (statusCode == HttpStatus.SC_OK) {
                byte[] responseBody = postMethod.getResponseBody();
                response = new String(responseBody, UTF8);
            } else {
                logger.error("Kode status respons = " + postMethod.getStatusCode());
            }
        } catch (HttpException e) {
            logger.error("Terjadi kesalahan fatal. Protokol mungkin tidak sesuai atau isi respons bermasalah", e);
        } catch (IOException e) {
            logger.error("Terjadi kesalahan jaringan", e);
        } finally {
            if (postMethod != null) {
                postMethod.releaseConnection();
                postMethod = null;
            }
        }
        return response;
    }


    public static String URLPostJSONParamsForException(String url, String busiParams, Map<String, Object> headParams)
            throws Exception {
        logger.info("URLPostJSONParams>>>url>>>" + url + ">>>busiParams>>>" + busiParams + ">>>headParams>>>" +
				headParams);
        String response = EMPTY;
        PostMethod postMethod = null;
        try {
            postMethod = new PostMethod(url);
            // Masukkan header formulir ke postMethod.
            if (headParams != null && !headParams.isEmpty()) {
                Set<String> headKeySet = headParams.keySet();
                for (String key : headKeySet) {
                    Object value = headParams.get(key);
                    postMethod.setRequestHeader(key, String.valueOf(value));
                }
            }
            RequestEntity se = new StringRequestEntity(busiParams, "application/json", UTF8);
            postMethod.setRequestEntity(se);
            // Jalankan postMethod.
            int statusCode = client.executeMethod(postMethod);
            if (statusCode == HttpStatus.SC_OK) {
                byte[] responseBody = postMethod.getResponseBody();
                response = new String(responseBody, UTF8);
            } else {
                logger.error("Kode status respons = " + postMethod.getStatusCode());
            }
        } catch (IOException e) {
            logger.error("Terjadi kesalahan jaringan", e);
        } finally {
            if (postMethod != null) {
                postMethod.releaseConnection();
                postMethod = null;
            }
        }
        return response;
    }

    /**
     * Kirim data dengan metode GET.
     *
     * @param url
     * @param params
     * @param enc
     */
    public static String URLGet(String url, Map<String, String> params, String enc) {
        String response = EMPTY;
        GetMethod getMethod = null;
        StringBuffer strtTotalURL = new StringBuffer(EMPTY);
        if (strtTotalURL.indexOf("?") == -1) {
            strtTotalURL.append(url).append("?").append(getUrl(params, enc));
        } else {
            strtTotalURL.append(url).append("&").append(getUrl(params, enc));
        }
        logger.info("URL permintaan GET = \n" + strtTotalURL.toString());
        try {
            getMethod = new GetMethod(strtTotalURL.toString());
            getMethod.setRequestHeader("Content-Type", "application/x-www-form-urlencoded;charset=" + enc);
            // Jalankan getMethod.
            int statusCode = client.executeMethod(getMethod);
            if (statusCode == HttpStatus.SC_OK) {
                response = getMethod.getResponseBodyAsString();
            } else {
                logger.debug("Kode status respons = " + getMethod.getStatusCode());
            }
        } catch (HttpException e) {
            logger.error("Terjadi kesalahan fatal. Protokol mungkin tidak sesuai atau isi respons bermasalah", e);
        } catch (IOException e) {
            logger.error("Terjadi kesalahan jaringan", e);
        } finally {
            if (getMethod != null) {
                getMethod.releaseConnection();
                getMethod = null;
            }
        }
        return response;
    }


    public static String URLGetForException(String url, Map<String, String> params, String enc) throws Exception {
        String response = EMPTY;
        GetMethod getMethod = null;
        StringBuffer strtTotalURL = new StringBuffer(EMPTY);
        if (strtTotalURL.indexOf("?") == -1) {
            strtTotalURL.append(url).append("?").append(getUrl(params, enc));
        } else {
            strtTotalURL.append(url).append("&").append(getUrl(params, enc));
        }
        logger.info("URL permintaan GET = \n" + strtTotalURL.toString());
        try {
            getMethod = new GetMethod(strtTotalURL.toString());
            getMethod.setRequestHeader("Content-Type", "application/x-www-form-urlencoded;charset=" + enc);
            // Jalankan getMethod.
            int statusCode = client.executeMethod(getMethod);
            if (statusCode == HttpStatus.SC_OK) {
                response = getMethod.getResponseBodyAsString();
            } else {
                logger.debug("Kode status respons = " + getMethod.getStatusCode());
                throw new Exception("Kode status respons tidak sesuai");
            }
        } finally {
            if (getMethod != null) {
                getMethod.releaseConnection();
                getMethod = null;
            }
        }
        return response;
    }

    /**
     * Buat string URL dari Map.
     *
     * @param map
     * @param valueEnc
     */
    private static String getUrl(Map<String, String> map, String valueEnc) {
        if (null == map || map.keySet().size() == 0) {
            return (EMPTY);
        }
        StringBuffer url = new StringBuffer();
        Set<String> keys = map.keySet();
        for (Iterator<String> it = keys.iterator(); it.hasNext(); ) {
            String key = it.next();
            if (map.containsKey(key)) {
                String val = map.get(key);
                String str = val != null ? val : EMPTY;
                try {
                    str = URLEncoder.encode(str, valueEnc);
                } catch (UnsupportedEncodingException e) {
                    e.printStackTrace();
                }
                url.append(key).append("=").append(str).append(URL_PARAM_CONNECT_FLAG);
            }
        }
        String strURL = EMPTY;
        strURL = url.toString();
        if (URL_PARAM_CONNECT_FLAG.equals(EMPTY + strURL.charAt(strURL.length() - 1))) {
            strURL = strURL.substring(0, strURL.length() - 1);
        }
        return (strURL);
    }
}

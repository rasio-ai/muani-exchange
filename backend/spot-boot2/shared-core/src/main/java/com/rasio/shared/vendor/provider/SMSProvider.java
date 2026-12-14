package com.rasio.shared.vendor.provider;


import lombok.extern.slf4j.Slf4j;
import org.dom4j.DocumentException;

import com.rasio.shared.util.MessageResult;

import java.io.IOException;

public interface SMSProvider {
    /**
     * Kirim satu pesan SMS.
     *
     * @param mobile  Nomor ponsel
     * @param content Isi SMS
     * @return
     * @throws Exception
     */
    MessageResult sendSingleMessage(String mobile, String content) throws Exception;

    /**
     * Kirim satu pesan SMS.
     *
     * @param mobile  Nomor ponsel
     * @param content Isi SMS
     * @return
     * @throws Exception
     */
    MessageResult sendMessageByTempId(String mobile, String content,String templateId) throws Exception;

    /**
     * Kirim SMS dengan isi khusus.
     * @param mobile
     * @param content
     * @return
     * @throws Exception
     */
    MessageResult sendCustomMessage(String mobile, String content) throws Exception;
    
    /**
     * Kirim kode verifikasi melalui SMS.
     *
     * @param mobile     Nomor ponsel
     * @param verifyCode Kode verifikasi
     * @return
     * @throws Exception
     */
    default MessageResult sendVerifyMessage(String mobile, String verifyCode) throws Exception {
        return sendSingleMessage(mobile, formatVerifyCode(verifyCode));
    }

    /**
     * Ambil format pesan kode verifikasi.
     *
     * @param code
     * @return
     */
    default String formatVerifyCode(String code) {
        return String.format("%s", code);
    }

    /**
     * Kirim SMS internasional.
     *
     * @param content
     * @param phone
     * @return
     */
    default MessageResult sendInternationalMessage(String content, String phone) throws IOException, DocumentException {
        return null;
    }
}

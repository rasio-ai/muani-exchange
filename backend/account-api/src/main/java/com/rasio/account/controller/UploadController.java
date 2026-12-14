package com.rasio.account.controller;

import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.storage.ImageUploadService;
import com.rasio.shared.storage.UploadResult;
import com.rasio.shared.util.MessageResult;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload gambar publik. Autentikasi tidak berubah (MemberInterceptor pada /**, upload tidak dikecualikan).
 * Validasi (ukuran, magic bytes JPEG/PNG/GIF, ekstensi dari tipe terdeteksi) ada di {@link ImageUploadService}.
 * Tanpa file temp, tanpa log isi file/base64.
 */
@Controller
@Slf4j
public class UploadController {

    @Autowired
    private ImageUploadService imageUploadService;
    @Autowired
    private LocaleMessageSourceService sourceService;

    // ponytail: upload/oss/image dan upload/local/image kini satu jalur dan berakhir di storage yang sama;
    // dua path dipertahankan hanya demi kompatibilitas klien (web-front/iOS memakai oss, local lama). Hapus salah satu bila semua klien sudah migrasi.
    @RequestMapping(value = {"upload/oss/image", "upload/local/image"}, method = RequestMethod.POST)
    @ResponseBody
    public MessageResult uploadImage(@RequestParam("file") MultipartFile file) {
        try {
            return ok(imageUploadService.uploadPublic("", file.getInputStream(), file.getSize(), file.getOriginalFilename()));
        } catch (IllegalArgumentException e) {
            return rejected(e);
        } catch (Exception e) {
            return failed(e);
        }
    }

    /** Klien Android: base64Data = "data:image/jpeg;base64,...". */
    @RequestMapping(value = "/upload/oss/base64", method = RequestMethod.POST)
    @ResponseBody
    public MessageResult base64UpLoad(@RequestParam String base64Data) {
        try {
            return ok(imageUploadService.uploadPublic("", imageUploadService.decodeBase64Image(base64Data), null));
        } catch (IllegalArgumentException e) {
            return rejected(e);
        } catch (Exception e) {
            return failed(e);
        }
    }

    private MessageResult ok(UploadResult r) {
        MessageResult mr = new MessageResult(0, sourceService.getMessage("UPLOAD_SUCCESS"));
        mr.setData(r.getPublicUrl());
        return mr;
    }

    private MessageResult rejected(IllegalArgumentException e) {
        log.warn("upload rejected: {}", e.getMessage()); // pesan service tidak memuat isi file
        return MessageResult.error(500, sourceService.getMessage("FORMAT_NOT_SUPPORT"));
    }

    private MessageResult failed(Exception e) {
        log.error("upload failed", e);
        return MessageResult.error(500, sourceService.getMessage("SYSTEM_ERROR"));
    }
}

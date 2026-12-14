package com.rasio.shared.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Penyaji file mode local (storage.provider=local, default). Aktif hanya untuk dev/test tanpa CDN.
 * PUBLIC: GET /storage/public/** ; PRIVATE: GET /storage/private/**?expires=&sig= (HMAC, lihat LocalObjectStorage.verifyAndOpen).
 * Hanya image/jpeg|png|gif dari ekstensi key (key dibuat ImageUploadService dari magic bytes); selain itu 404.
 * Key divalidasi requireSafeKey (anti traversal); direktori tidak pernah disajikan (tanpa listing).
 * ponytail: tanpa Range/ETag/Content-Length; produksi memakai CDN/S3, bukan jalur ini.
 */
@Controller
@ConditionalOnProperty(name = "storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalStorageController {

    private static final String PUBLIC_PATTERN = "/storage/public/**";
    private static final String PRIVATE_PATTERN = "/storage/private/**";

    private final LocalObjectStorage storage;

    @Autowired
    public LocalStorageController(LocalObjectStorage storage) {
        this.storage = storage;
    }

    @RequestMapping(value = PUBLIC_PATTERN, method = RequestMethod.GET)
    public void servePublic(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String key = keyAfter(req, PUBLIC_PATTERN);
        String type = contentType(key);
        if (type == null) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        InputStream in;
        try {
            in = storage.openPublic(key);
        } catch (IllegalArgumentException | NoSuchFileException e) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        write(resp, in, type, "public, max-age=3600");
    }

    @RequestMapping(value = PRIVATE_PATTERN, method = RequestMethod.GET)
    public void servePrivate(HttpServletRequest req, HttpServletResponse resp,
                             @RequestParam(value = "expires", required = false) Long expires,
                             @RequestParam(value = "sig", required = false) String sig) throws IOException {
        String key = keyAfter(req, PRIVATE_PATTERN);
        InputStream in;
        try {
            if (expires == null) {
                throw new SecurityException("missing expires");
            }
            in = storage.verifyAndOpen(key, expires, sig);
        } catch (SecurityException e) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        } catch (IllegalArgumentException | NoSuchFileException e) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String type = contentType(key);
        if (type == null) {
            in.close();
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        write(resp, in, type, "private, no-store");
    }

    private static void write(HttpServletResponse resp, InputStream in, String type, String cacheControl) throws IOException {
        try {
            resp.setHeader("X-Content-Type-Options", "nosniff");
            resp.setHeader("Cache-Control", cacheControl);
            resp.setContentType(type);
            StreamUtils.copy(in, resp.getOutputStream());
        } finally {
            in.close();
        }
    }

    private static String keyAfter(HttpServletRequest req, String pattern) {
        String path = (String) req.getAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        return new AntPathMatcher().extractPathWithinPattern(pattern, path);
    }

    /** Hanya JPEG/PNG/GIF; selain itu null (-> 404). */
    static String contentType(String key) {
        String k = key.toLowerCase();
        if (k.endsWith(".jpg") || k.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (k.endsWith(".png")) {
            return "image/png";
        }
        if (k.endsWith(".gif")) {
            return "image/gif";
        }
        return null;
    }
}

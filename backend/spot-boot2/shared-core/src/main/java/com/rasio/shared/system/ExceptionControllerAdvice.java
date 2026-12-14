package com.rasio.shared.system;

import com.rasio.shared.service.LocaleMessageSourceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;

import com.rasio.shared.exception.GeeTestException;
import com.rasio.shared.exception.InformationExpiredException;
import com.rasio.shared.util.MessageResult;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 23 Desember 2020
 */
@ControllerAdvice
@Slf4j
public class ExceptionControllerAdvice {
    /**
     * Tangani pengecualian saat penguncian optimistis gagal
     *
     * @param ex
     * @return
     */
    @Autowired
    private LocaleMessageSourceService msService;

    @ResponseBody
    @ExceptionHandler(value = ObjectOptimisticLockingFailureException.class)
    public MessageResult myErrorHandler(ObjectOptimisticLockingFailureException ex) {
        ex.printStackTrace();
        log.info(">>>Menangani kegagalan penguncian optimistis>>", ex);
        MessageResult result = MessageResult.error(6000, msService.getMessage("DATA_OUT_OF_DATE"));
        return result;
    }

    /**
     * Tangani pengecualian parameter
     *
     * @param e
     * @return
     */
    @ResponseBody
    @ExceptionHandler(value = IllegalArgumentException.class)
    public MessageResult myErrorHandler(IllegalArgumentException e) {
        e.printStackTrace();
        log.info(">>>Menangani kesalahan parameter>>", e);
        MessageResult result = MessageResult.error(e.getMessage());
        return result;
    }

    /**
     * Tangani pengecualian pengikatan parameter
     *
     * @param e
     * @return
     */
    @ResponseBody
    @ExceptionHandler(value = ServletRequestBindingException.class)
    public MessageResult myErrorHandler(ServletRequestBindingException e) {
        e.printStackTrace();
        log.info(">>>Menangani kesalahan pengikatan parameter>>", e);
        MessageResult result = MessageResult.error(3000, msService.getMessage("PARAMETER_BINDING_ERROR"));
        return result;
    }


//    @ResponseBody
//    @ExceptionHandler(value = RedisConnectionFailureException.class)
//    public MessageResult myErrorHandler(RedisConnectionFailureException e) {
//        e.printStackTrace();
//        MessageResult result = MessageResult.error(2000, "NETWORK_ABNORMALITY");
//        return result;
//    }

    /**
     * Tangani pengecualian data kedaluwarsa
     *
     * @param ex
     * @return
     */
    @ResponseBody
    @ExceptionHandler(value = InformationExpiredException.class)
    public MessageResult myErrorHandler(InformationExpiredException ex) {
        ex.printStackTrace();
        log.info(">>>Menangani kesalahan data kedaluwarsa>>", ex);
        MessageResult result = MessageResult.error(msService.getMessage("DATA_OUT_OF_DATE"));
        return result;
    }

    /**
     * Tangani pengecualian saat verifikasi GeeTest gagal
     *
     * @param ex
     * @return
     */
    @ResponseBody
    @ExceptionHandler(value = GeeTestException.class)
    public MessageResult myErrorHandler(GeeTestException ex) {
        ex.printStackTrace();
        log.info(">>>Menangani kegagalan verifikasi GeeTest>>", ex);
        MessageResult result = MessageResult.error(ex.getMessage());
        return result;
    }

    /**
     * Tangani pengecualian
     *
     * @param ex
     * @return
     */
    @ResponseBody
    @ExceptionHandler(value = Exception.class)
    public MessageResult myErrorHandler(Exception ex) {
        ex.printStackTrace();
        log.info(">>>Menangani pengecualian>>", ex);
        MessageResult result = MessageResult.error(msService.getMessage("UNKNOWN_ERROR"));
        return result;
    }

    /**
     * @param
     * @return
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description HttpRequestMethodNotSupportedException untuk metode HTTP yang tidak didukung.
     * @date 2019/2/28 17:32
     */
    @ResponseBody
    @ExceptionHandler(value = HttpRequestMethodNotSupportedException.class)
    public MessageResult httpRequestMethodNotSupportedException(HttpRequestMethodNotSupportedException ex) {
        ex.printStackTrace();
        log.info(">>>Menangani kesalahan metode permintaan>>", ex);
        String methods = "";
        //Metode permintaan yang didukung
        String[] supportedMethods = ex.getSupportedMethods();
        for (String method : supportedMethods) {
            methods += method;
        }
        MessageResult result = MessageResult.error("Request method " + ex.getMethod() + "  not supported !" +
                " supported method : " + methods + "!");
        return result;
    }
}

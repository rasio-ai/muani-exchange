package com.rasio.account.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.rasio.shared.exception.GeeTestException;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.account.system.GeetestLib;

import javax.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.HashMap;

/**
 * Verifikasi GeeTest
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 14 Maret 2020
 */
//@Aspect
//@Component
@Slf4j
public class GeeTestAspect {
    @Autowired
    private GeetestLib gtSdk;
    @Autowired
    private LocaleMessageSourceService msService;

    private ThreadLocal<Long> startTime = new ThreadLocal<>();
    
 // "||execution(public * com.rasio.account.controller.SmsController.resetPasswordCode(..))"+
    @Pointcut("execution(public * com.rasio.account.controller.RegisterController.registerByEmail(..))"+
            "||execution(public * com.rasio.account.controller.RegisterController.sendResetPasswordCode(..))")
    public void geeTest() {

    }
    @Pointcut("execution(public * com.rasio.account.controller.SmsController.sendCheckCode(..))" +
            "||execution(public * com.rasio.account.controller.RegisterController.sendRegEmail(..))")
    public void webControllerAspect(){

    }
    @Before("webControllerAspect()")
    public void doWebBefore(JoinPoint joinPoint){
        log.info(">>>>>>>>>>>>>>>>>>Mengirim kode verifikasi pendaftaran>>>>>>>>>>");
        sendVerifyCode(joinPoint);
    }

    private void sendVerifyCode(JoinPoint joinPoint) {
        startTime.set(System.currentTimeMillis());
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String ip = request.getHeader("X-Real-IP");
        // Catat isi permintaan
        log.info("Jalur permintaan : " + request.getRequestURL().toString());
        log.info("Metode HTTP : " + request.getMethod());
        log.info("Alamat IP permintaan  : " + ip);
        log.info("Metode pengendali permintaan : " + joinPoint.getSignature().getDeclaringTypeName() + "." + joinPoint.getSignature().getName());
        log.info("Parameter permintaan : " + Arrays.toString(joinPoint.getArgs()));
    }

    @AfterReturning(pointcut = "webControllerAspect()")
    public void doWebAfterReturning()  {
        log.info("Durasi pemrosesan：" + (System.currentTimeMillis() - startTime.get()) + "ms");
        log.info("<<<<<<<<<<<<<<<<<<<<<<<<<<<<<Kode verifikasi berhasil dikirim<<<<<<<<<<<<<<<<<<<<<<<<");
    }

    @Before("geeTest()")
    public void doBefore(JoinPoint joinPoint) throws Throwable {
        log.info("❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤❤");
        gee(joinPoint);
    }



    public void gee(JoinPoint joinPoint) throws GeeTestException {
        startTime.set(System.currentTimeMillis());
        // Catat isi permintaan saat diterima
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attributes.getRequest();
        String ip = request.getHeader("X-Real-IP");
        String challenge = request.getParameter(GeetestLib.fn_geetest_challenge);
        String validate = request.getParameter(GeetestLib.fn_geetest_validate);
        String seccode = request.getParameter(GeetestLib.fn_geetest_seccode);
        log.info(">>>>>>>>>>>>challenge>>>>"+challenge);
        log.info(">>>>>>>>>>>>validate>>>>"+validate);
        log.info(">>>>>>>>>>>>seccode>>>>"+seccode);
        log.info(">>>>>>>>"+ip+">>>>>>>>>");
        //Ambil status gt-server dari sesi
        Integer gt_server_status_code=(Integer) request.getSession().getAttribute(gtSdk.gtServerStatusSessionKey);
        //Ambil userid dari sesi
        String userid = (String)request.getSession().getAttribute("userid");
        //Parameter khusus, opsional
        HashMap<String, String> param = new HashMap<String, String>();
        param.put("user_id", userid); //ID pengguna situs
        //param.put("client_type", "web"); //web: browser di komputer; h5: browser di ponsel, termasuk web_view yang sepenuhnya tertanam dalam aplikasi seluler; native: integrasi SDK native ke dalam aplikasi
        param.put("ip_address", ip); //Kirim alamat IP yang disertakan dalam permintaan verifikasi pengguna

        int gtResult = 0;
        log.info(">>>>>>>>>>>>Mengambil status get-server dari sesi>>>>>"+gt_server_status_code);
        if (null != gt_server_status_code && gt_server_status_code == 1) {
            //Jika gt-server berfungsi normal, lakukan verifikasi tahap kedua melalui gt-server
            gtResult = gtSdk.enhencedValidateRequest(challenge, validate, seccode, param);
        } else {
            // Jika gt-server tidak berfungsi normal, lakukan verifikasi dalam mode failback
            System.out.println("failback:use your own server captcha validate");
            gtResult = gtSdk.failbackValidateRequest(challenge, validate, seccode);
        }
        log.info(">>>>>>>>>>>>Mengambil status gtResult dari sesi>>>>>"+gtResult);
        if (gtResult!=1){
            throw new GeeTestException(msService.getMessage("GEETEST_FAIL"));
        }
        // Catat isi permintaan
        log.info("Jalur permintaan : " + request.getRequestURL().toString());
        log.info("Metode HTTP : " + request.getMethod());
        log.info("Alamat IP permintaan  : " + ip);
        log.info("Metode pengendali permintaan : " + joinPoint.getSignature().getDeclaringTypeName() + "." + joinPoint.getSignature().getName());
        log.info("Parameter permintaan : " + Arrays.toString(joinPoint.getArgs()));
    }

    @AfterReturning(pointcut = "geeTest()")
    public void doAfterReturning() {
        log.info("Durasi pemrosesan：" + (System.currentTimeMillis() - startTime.get()) + "ms");
        log.info("↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑↑");
        startTime.remove();
    }
}

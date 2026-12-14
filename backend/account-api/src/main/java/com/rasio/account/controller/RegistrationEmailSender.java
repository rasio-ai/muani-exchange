package com.rasio.account.controller;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;
import org.springframework.util.StringUtils;

import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Mengirim kode verifikasi registrasi lewat SMTP (JavaMailSender).
 * Tanpa state per-permintaan: tiap panggilan membangun MimeMessage sendiri (aman untuk konkurensi).
 */
@Component
@Slf4j
public class RegistrationEmailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final String company;
    private final Configuration cfg = new Configuration(Configuration.VERSION_2_3_26);

    @Autowired
    public RegistrationEmailSender(JavaMailSender mailSender,
                                   @Value("${spring.mail.username}") String from,
                                   @Value("${spark.system.name}") String company) {
        this.mailSender = mailSender;
        this.from = from;
        this.company = company;
        cfg.setClassForTemplateLoading(RegistrationEmailSender.class, "/templates");
    }

    /** @return true bila SMTP menerima pesan; false pada kegagalan apa pun (detail hanya di log). */
    public boolean send(String email, String code) {
        if (mailSender instanceof JavaMailSenderImpl
                && !StringUtils.hasText(((JavaMailSenderImpl) mailSender).getHost())) {
            log.warn("registration email not sent: spring.mail.host is not configured");
            return false;
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true);
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject(company);
            Map<String, Object> model = new HashMap<>(16);
            model.put("code", code);
            Template template = cfg.getTemplate("bindCodeEmail.ftl");
            helper.setText(FreeMarkerTemplateUtils.processTemplateIntoString(template, model), true);
            mailSender.send(mimeMessage);
            return true;
        } catch (MailException | MessagingException | IOException | TemplateException e) {
            // ponytail: hanya nama kelas exception yang dicatat (pesan SMTP bisa memuat host/akun); tambah detail bila perlu debug.
            log.warn("registration email send failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }
}

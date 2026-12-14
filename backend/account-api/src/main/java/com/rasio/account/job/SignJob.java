package com.rasio.account.job;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.rasio.shared.constant.SignStatus;
import com.rasio.shared.entity.Sign;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.SignService;
import com.rasio.shared.util.DateUtil;

import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description: Tugas terjadwal untuk kegiatan check-in
 * @date 2019/5/410:41
 */
@Component
@Slf4j
public class SignJob {
    @Autowired
    private MemberService memberService;
    @Autowired
    private SignService signService;

    // Periksa apakah kegiatan check-in sudah berakhir. Jika belum, ubah hak check-in anggota
    @Scheduled(cron = "0 0 0 * * ?")
    @Transactional(rollbackFor = Exception.class)
    public void job() {
        Sign sign = signService.fetchUnderway();
        if (sign == null){
            log.info("sign = { null }");
            return;
        }
        log.info("sign = {}" ,sign);
        memberService.resetSignIn();//Berikan hak check-in
        //Periksa apakah kegiatan hari ini sudah berakhir
        int compare = DateUtil.compare(sign.getEndDate(), new Date());
        log.info("Bandingkan waktu" );
        log.info("compare = {}" ,compare);
        if (compare != 1) {
            sign.setStatus(SignStatus.FINISH);//Tutup kegiatan check-in jika waktu saat ini kurang dari atau sama dengan waktu berakhir
        }
    }

}

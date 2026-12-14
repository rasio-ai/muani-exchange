package com.rasio.shared.dto;

import lombok.Data;

import javax.persistence.*;

/**
 * @Description:
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date: create in 21:23 2019/6/27
 * @Modified:
 */
@Entity
@Data
@Table(name = "tb_sms")
public class SmsDTO {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * key
     */
    private String keyId;

    /**
     * Secret
     */
    private String keySecret;

    /**
     * ID tanda tangan SMS (4334)
     */
    private String signId;


    /**
     * ID templat (6299)
     */
    private String templateId;


    /**
     * 0: dapat digunakan; 1: tidak dapat digunakan
     */
    private String smsStatus;

    /**
     * Nama perusahaan yang terintegrasi ( chuangrui  , gongxintong)
     */
    private String smsName;







}

package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.SysAdvertiseLocation;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Iklan sistem
 * @date 2019/1/6 15:06
 */
@Entity
@Data
@Table
public class SysAdvertise {

    @Id
    private String serialNumber;//Nomor
    @Excel(name = "Nama iklan sistem", orderNum = "1", width = 20)
    @NotBlank(message = "Nama iklan wajib diisi")
    private String name;//Nama
    @Excel(name = "Posisi iklan sistem", orderNum = "1", width = 20)
    @NotNull(message = "Posisi iklan wajib dipilih")
    private SysAdvertiseLocation sysAdvertiseLocation;//Posisi iklan
    
    @Excel(name = "Bahasa iklan", orderNum = "1", width = 20)
    @NotBlank(message = "Bahasa iklan wajib diisi")
    private String lang;//Bahasa iklan
    
    @Excel(name = "Waktu mulai", orderNum = "1", width = 20)
    @NotBlank(message = "Waktu mulai wajib diisi")
    private String startTime;//Waktu mulai
    @Excel(name = "Waktu berakhir", orderNum = "1", width = 20)
    @NotBlank(message = "Waktu berakhir wajib diisi")
    private String endTime;//Waktu berakhir
    //Gambar iklan
    @Excel(name = "url", orderNum = "1", width = 20)
    private String url;

    /**
     * URL gambar
     */
    private String linkUrl;
    
    private String remark;//Catatan

    @NotNull(message = "Status wajib dipilih")
    private CommonStatus status = CommonStatus.NORMAL;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @Column(columnDefinition = "TEXT")
    @Basic(fetch = FetchType.LAZY)
    private String content;

    private String author;

    private int sort = 0 ;

}

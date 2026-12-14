package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.SysHelpClassification;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Bantuan sistem
 * @date 2019/1/9 9:38
 */
@Entity
@Data
@Table(name = "sys_help")
public class SysHelp {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    @Excel(name = "ID", orderNum = "1", width = 20)
    private Long id;

    @Excel(name = "Judul artikel bantuan", orderNum = "1", width = 20)
    @NotBlank(message = "Judul wajib diisi")
    private String title;

    @Excel(name = "Kategori", orderNum = "1", width = 20)
    @NotNull(message = "Kategori wajib dipilih")
    private SysHelpClassification sysHelpClassification;

    @Excel(name = "Alamat gambar", orderNum = "1", width = 20)
    private String imgUrl = "";

    @Excel(name = "Waktu pembuatan", orderNum = "1", width = 20)
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @NotNull(message = "Status wajib dipilih")
    private CommonStatus status = CommonStatus.NORMAL;

    /**
     * Berlaku jika jenisnya bukan kode QR; berisi materi seperti panduan pemula, panduan setoran, dan panduan perdagangan.
     */
    @Column(columnDefinition="TEXT")
    @Basic(fetch=FetchType.LAZY)
    private String content = "";

    private String author = "admin";

    private int sort = 0 ;

    /**
     * Apakah disematkan di bagian atas (0: disematkan, 1: tidak disematkan (bawaan))
     */
    private String isTop;
    
    /**
     * Bahasa artikel
     */
    private String lang = "CN";

}

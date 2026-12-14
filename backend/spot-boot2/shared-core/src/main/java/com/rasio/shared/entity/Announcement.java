package com.rasio.shared.entity;

import com.rasio.shared.constant.AnnouncementClassification;
import com.rasio.shared.constant.SysHelpClassification;
import com.fasterxml.jackson.annotation.JsonFormat;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Pengumuman
 * @date 2019/3/5 14:59
 */
@Entity
@Data
@Table
public class Announcement {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @NotNull(message = "Judul wajib diisi")
    private String title;

    @Column(columnDefinition="TEXT")
    @Basic(fetch=FetchType.LAZY)
    private String content;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    
    @Excel(name = "Kategori", orderNum = "1", width = 20)
    @NotNull(message = "Kategori wajib dipilih")
    private AnnouncementClassification announcementClassification;
    
    //Apakah ditampilkan
    private Boolean isShow;

    //Bahasa
    private String lang;
    
    //Apakah disematkan di bagian atas
    private String isTop;

    @Column(nullable = true)
    private String imgUrl;

    private int sort = 0 ;
}

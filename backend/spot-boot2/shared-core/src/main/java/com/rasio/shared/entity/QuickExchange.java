package com.rasio.shared.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Data
public class QuickExchange {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @NotNull
    private Long memberId; // Pengguna yang melakukan penukaran

    private String fromUnit; // Aset asal

    private String toUnit; // Aset tujuan

    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal rate; // Rasio penukaran

    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal amount; // Jumlah aset asal yang ditukarkan

    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal exAmount; // Jumlah aset tujuan hasil penukaran

    // Status (0: belum dieksekusi, 1: sudah dieksekusi, 2: dibatalkan oleh pengguna, 3: ditarik kembali oleh administrator)
    private int status = 0;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}

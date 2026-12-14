package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Transient;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
@Table
public class ActivityOrder {
	@GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
	
	/**
	 * ID aktivitas
	 */
	private Long activityId;
	
	@Transient
	private String activityName;
	
	private Long memberId;
	
	/**
     * Status: 0: sementara; 1: belum terisi; 2: sudah terisi; 3: dibatalkan
     */
    @NotNull
    private int state = 1;
    
    /**
     * Jenis aktivitas (0: tidak diketahui; 1: penawaran perdana berdasarkan urutan pembelian; 2: penawaran perdana dengan alokasi proporsional; 3: pembagian berdasarkan kepemilikan aset; 4: pemesanan aset bebas)
     */
    @NotNull
    private int type = 0;
    
    /**
     * Berlaku saat type=3, menunjukkan jumlah aset yang dibekukan
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
	private BigDecimal freezeAmount = BigDecimal.ZERO;
	
    /**
     * Jumlah aset yang diperoleh
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
	private BigDecimal amount = BigDecimal.ZERO;
	
	/**
	 * Harga aset yang diperoleh (kolom ini tidak berlaku saat type=3)
	 */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
	private BigDecimal price = BigDecimal.ZERO;
	
    //Nilai transaksi, tidak berlaku saat type=3
    @Column(columnDefinition = "decimal(26,16) DEFAULT 0 ")
    private BigDecimal turnover = BigDecimal.ZERO;
    
    //Satuan aset
    private String coinSymbol;
    
    //Satuan penyelesaian transaksi (saat type=3, ini adalah simbol aset yang dibekukan)
    private String baseSymbol;
    
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    
    
}

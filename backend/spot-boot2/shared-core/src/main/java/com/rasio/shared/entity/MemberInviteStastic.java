package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import javax.validation.constraints.NotNull;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/**
 * Peringkat keseluruhan mitra referral (diperbarui setiap hari)
 * Perbedaan utama dengan peringkat harian, mingguan, dan bulanan (tabel MemberInviteStasticRank): peringkat keseluruhan menyimpan nominal komisi referral, sedangkan peringkat per periode tidak.
 * Peringkat keseluruhan juga tidak menyimpan salinan historis, sedangkan peringkat per periode dapat dilihat untuk tanggal sebelumnya.
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * 
 */
@Entity
@Data
@Table(uniqueConstraints ={@UniqueConstraint(columnNames="memberId")})
public class MemberInviteStastic {
	@GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
	
	private Long memberId;
	
	/**
	 * Pengenal akun pengguna: nomor ponsel atau alamat email
	 */
	private String userIdentify;
	
	/**
     * Total komisi referral (BTC)
     */
	@JsonIgnore
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal btcReward = BigDecimal.ZERO;
    
    /**
     * Total komisi referral (ETH)
     */
	@JsonIgnore
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal ethReward = BigDecimal.ZERO;
    
    /**
     * Total komisi referral (USDT)
     */
	@JsonIgnore
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal usdtReward = BigDecimal.ZERO;
    
    /**
     * Komisi referral lainnya (format JSON {"LTC":123, "EOS":22.3})
     */
    private String otherReward;
    
    /**
     * Total komisi referral setelah konversi (perkiraan setara USDT untuk memeringkat pengguna berdasarkan total komisi)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal estimatedReward = BigDecimal.ZERO;
    
    /**
     * Hadiah tambahan (setara USDT)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal extraReward = BigDecimal.ZERO;
    
    /**
     * Jumlah teman yang diundang di tingkat pertama
     */
    private int levelOne;
    
    /**
     * Jumlah teman yang diundang di tingkat kedua
     */
    private int levelTwo;
    
    /**
     * Apakah akun bot (0: tidak, 1: ya)
     */
    @JsonIgnore
    private int isRobot = 0;

    /**
     * Tanggal statistik
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Tanggal statistik'")
    @NotNull
    private String stasticDate;
}

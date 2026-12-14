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

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

/**
 * Data peringkat undangan harian, mingguan, dan bulanan
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 *
 */
@Entity
@Data
public class MemberInviteStasticRank {
	@GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
	
	private Long memberId;
	
	/**
	 * Pengenal akun pengguna: nomor ponsel atau alamat email
	 */
	private String userIdentify;
	
    /**
     * Jumlah teman yang diundang di tingkat pertama
     */
    private int levelOne;
    
    /**
     * Jumlah teman yang diundang di tingkat kedua
     */
    private int levelTwo;
    
    /**
     * Jenis: 0 = peringkat harian, 1 = peringkat mingguan, 2 = peringkat bulanan
     */
    @NotNull
    private int type;
    
    /**
     * Apakah akun bot (0: tidak, 1: ya)
     */
    @JsonIgnore
    private int isRobot = 0;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date stasticDate;
}

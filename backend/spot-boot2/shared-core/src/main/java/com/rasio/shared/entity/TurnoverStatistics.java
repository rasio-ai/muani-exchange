package com.rasio.shared.entity;

import com.rasio.shared.constant.TransactionTypeEnum;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import lombok.ToString;
import org.bson.types.Decimal128;
import org.springframework.data.mongodb.core.mapping.Document;

import javax.persistence.Column;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.math.BigDecimal;
import java.util.Date;



@Data
@Document(collection = "turnover_statistics")
@ToString
public class TurnoverStatistics {
    /**
     * Tanggal transaksi: satuan terkecil untuk statistik adalah hari
     */
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd")
    private Date date ;

    private int year ;

    @Max(value = 12)
    @Min(value = 1)
    private int month ;

    @Max(value = 31)
    @Min(value = 1)
    private int day ;

    @Enumerated(value = EnumType.STRING)
    private TransactionTypeEnum type ;

    /**
     * Zona perdagangan: jenis aset yang diizinkan dan ditetapkan oleh platform
     */
    private String unit;

    /**
     * Volume perdagangan hari tersebut: jumlah aset (coinUnit)
     */
    @Column(name = "Salary1", columnDefinition = "decimal(18,8)")
    private BigDecimal amount ;
    /**
     * Biaya transaksi dalam aset tersebut yang dipungut pada hari itu
     */
    @Column(name = "Salary1", columnDefinition = "decimal(18,8)")
    private BigDecimal fee ;

}

package com.rasio.shared.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NonNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotEmpty;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

@Data
@Entity
@Table(name="hot_transfer_record")
public class HotTransferRecord {

    public HotTransferRecord(){

    }
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id ;

    @JsonIgnore
    private Long adminId ;

    @CreationTimestamp
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date transferTime ;

    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Jumlah transfer'")
    private BigDecimal amount ;

    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Saldo dompet panas'")
    private BigDecimal balance ;

    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Biaya penambang'")
    private BigDecimal minerFee ;

    private String unit ;

    @Transient
    private String adminName ;

    private String coldAddress ;

    private String transactionNumber ;
}

package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/1/9 9:42
 */
@AllArgsConstructor
@Getter
public enum SysHelpClassification implements BaseEnum {

    HELP("Panduan pemula"),

    FAQ("Pertanyaan yang Sering Diajukan"),

    EXCHANGE("Panduan Perdagangan"),
    
    COININFO("Informasi Koin"),
    
    ANALYSIS("Analisis Teknikal Pasar"),
    
    PROTOCOL("Syarat dan Ketentuan"),
    
    OTHER("Lainnya"),
    
    QR_CODE("Kode QR aplikasi");

    @Setter
    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}

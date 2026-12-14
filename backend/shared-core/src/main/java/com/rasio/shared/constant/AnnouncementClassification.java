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
public enum AnnouncementClassification implements BaseEnum {

    NORMAL("Pengumuman umum"),

    ACTIVITY("Pengumuman kegiatan"),

    ASSETS("Pengumuman setoran dan penarikan"),
    
    SYSTEM("Pengumuman sistem"),
    
    LIST("Pengumuman pencatatan aset kripto"),
    
    APPROVE("Pengumuman pemungutan suara"),
    
    OTHER("Lainnya");

    @Setter
    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}

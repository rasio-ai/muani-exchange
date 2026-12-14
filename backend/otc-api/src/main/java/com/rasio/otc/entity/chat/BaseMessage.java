package com.rasio.otc.entity.chat;

import lombok.Data;
import lombok.ToString;

/**
 * Format dasar pesan obrolan.
 */

@Data
@ToString
public class BaseMessage {

    private String orderId ;

    private String uidTo ;

    private String uidFrom ;

    private String nameTo ;

    private String nameFrom ;

}

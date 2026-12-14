package com.rasio.otc.entity.chat;

import lombok.Data;
import lombok.ToString;

/**
 * Format penyimpanan pesan obrolan di MongoDB.
 */

@Data
@ToString(callSuper = true)
public class ChatMessageRecord extends BaseMessage{

    private String content ;

    private long sendTime ;

    private String sendTimeStr ;


}

package com.rasio.shared.vo;

import java.util.Date;

import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;

import org.hibernate.annotations.CreationTimestamp;

import com.rasio.shared.constant.PromotionLevel;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Data
public class MemberPromotionStasticVO {
    private Long id;

    //ID pengundang
    private Long inviterId;
    
    //ID pihak yang diundang
    private Long inviteesId;

    private PromotionLevel level;
    
    private Date createTime;
    
    private int count;
}

package com.rasio.account.entity;

import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.entity.Country;
import com.rasio.shared.entity.Location;
import com.rasio.shared.entity.Member;

import lombok.Builder;
import lombok.Data;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 31 Januari 2020
 */
@Data
@Builder
public class LoginInfo {
    private String username;
    private Location location;
    private MemberLevelEnum memberLevel;
    private String token;
    private String realName;
    private Country country;
    private String avatar;
    private String promotionCode;
    private long id;
    private int loginCount;
    private String superPartner;
    /**
     * Prefiks alamat promosi
     */
    private String promotionPrefix;

    /**
     * Hak check-in
     */
    private Boolean signInAbility;
    
    private int firstLevel = 0; // Jumlah teman rujukan tingkat 1
    private int secondLevel = 0; // Jumlah teman rujukan tingkat 2
    private int thirdLevel = 0; // Jumlah teman rujukan tingkat 3
    
    /**
     * Periksa apakah kegiatan check-in tersedia
     */
    private Boolean signInActivity;
    private  String memberRate ;

    public static LoginInfo getLoginInfo(Member member, String token, Boolean signInActivity, String prefix) {
        return LoginInfo.builder().location(member.getLocation())
                .memberLevel(member.getMemberLevel())
                .username(member.getUsername())
                .token(token)
                .realName(member.getRealName())
                .country(member.getCountry())
                .avatar(member.getAvatar())
                .promotionCode(member.getPromotionCode())
                .id(member.getId())
                .loginCount(member.getLoginCount())
                .superPartner(member.getSuperPartner())
                .promotionPrefix(prefix)
                .signInAbility(member.getSignInAbility())
                .signInActivity(signInActivity)
                .firstLevel(member.getFirstLevel())
                .secondLevel(member.getSecondLevel())
                .thirdLevel(member.getThirdLevel())
                .build();
    }
}

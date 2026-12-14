package com.rasio.shared.entity.transform;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.entity.Location;
import com.rasio.shared.entity.Member;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 11 Januari 2020
 */
@Builder
@Data
public class AuthMember implements Serializable {
    private static final long serialVersionUID = -4199550203850153635L;
    private long id;
    private String name;
    private String realName;
    private Location location;
    private String mobilePhone;
    private String email;
    private MemberLevelEnum memberLevel;
    private CommonStatus status;

    // ponytail: keep the old Redis wire type until all session writers/readers move to a versioned format.
    private Object writeReplace() {
        return new com.rasio.bitrade.entity.transform.AuthMember(this);
    }

    /**
     * Jika perlu menambahkan informasi, tambahkan di metode {@link #toAuthMember(Member)}.
     *
     * @param member
     * @return
     */
    public static AuthMember toAuthMember(Member member) {
        return AuthMember.builder()
                .id(member.getId())
                .name(member.getUsername())
                .realName(member.getRealName())
                .location(member.getLocation())
                .mobilePhone(member.getMobilePhone())
                .email(member.getEmail())
                .memberLevel(member.getMemberLevel())
                .status(member.getStatus())
                .build();
    }

}

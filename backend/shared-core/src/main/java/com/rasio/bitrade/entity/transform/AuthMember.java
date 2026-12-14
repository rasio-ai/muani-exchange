package com.rasio.bitrade.entity.transform;

import com.rasio.bitrade.constant.CommonStatus;
import com.rasio.bitrade.constant.MemberLevelEnum;
import com.rasio.bitrade.entity.Location;

import java.io.Serializable;

/** Stable Java serialization payload for Spring Session shared with the old Account/Spot JARs. */
public final class AuthMember implements Serializable {
    private static final long serialVersionUID = -4199550203850153635L;
    private final long id;
    private final String name;
    private final String realName;
    private final Location location;
    private final String mobilePhone;
    private final String email;
    private final MemberLevelEnum memberLevel;
    private final CommonStatus status;

    public AuthMember(com.rasio.shared.entity.transform.AuthMember member) {
        id = member.getId();
        name = member.getName();
        realName = member.getRealName();
        location = member.getLocation() == null ? null : new Location(member.getLocation());
        mobilePhone = member.getMobilePhone();
        email = member.getEmail();
        memberLevel = member.getMemberLevel() == null ? null : MemberLevelEnum.valueOf(member.getMemberLevel().name());
        status = member.getStatus() == null ? null : CommonStatus.valueOf(member.getStatus().name());
    }

    private Object readResolve() {
        return com.rasio.shared.entity.transform.AuthMember.builder()
                .id(id).name(name).realName(realName).location(location == null ? null : location.toCurrent())
                .mobilePhone(mobilePhone).email(email)
                .memberLevel(memberLevel == null ? null : com.rasio.shared.constant.MemberLevelEnum.valueOf(memberLevel.name()))
                .status(status == null ? null : com.rasio.shared.constant.CommonStatus.valueOf(status.name()))
                .build();
    }
}

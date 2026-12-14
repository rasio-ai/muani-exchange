package com.rasio.bitrade.entity;

import java.io.Serializable;

/** Matches the nested Location in the legacy session payload. Not a JPA entity. */
public final class Location implements Serializable {
    private static final long serialVersionUID = 2702083000011067232L;
    private final String country;
    private final String province;
    private final String city;
    private final String district;

    public Location(com.rasio.shared.entity.Location location) {
        country = location.getCountry();
        province = location.getProvince();
        city = location.getCity();
        district = location.getDistrict();
    }

    public com.rasio.shared.entity.Location toCurrent() {
        com.rasio.shared.entity.Location location = new com.rasio.shared.entity.Location();
        location.setCountry(country);
        location.setProvince(province);
        location.setCity(city);
        location.setDistrict(district);
        return location;
    }
}

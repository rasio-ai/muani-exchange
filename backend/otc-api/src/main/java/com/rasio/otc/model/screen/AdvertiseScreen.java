package com.rasio.otc.model.screen;

import com.rasio.shared.ability.ScreenAbility;
import com.rasio.shared.constant.AdvertiseControlStatus;
import com.rasio.shared.entity.QAdvertise;
import com.querydsl.core.types.dsl.BooleanExpression;

import lombok.Data;

import java.util.ArrayList;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Title: ${file_name}
 * @Description:
 * @date 2019/4/2711:45
 */
@Data
public class AdvertiseScreen implements ScreenAbility {

    AdvertiseControlStatus status;

    /**
     * Tambahkan syarat pencarian internal.
     *
     * @return
     */
    @Override
    public ArrayList<BooleanExpression> getBooleanExpressions() {
        ArrayList<BooleanExpression> booleanExpressions = new ArrayList<>();
        if (status != null) {
            booleanExpressions.add(QAdvertise.advertise.status.eq(status));
        }
        return booleanExpressions;
    }


}

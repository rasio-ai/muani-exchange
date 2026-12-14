package com.rasio.account.aspect;

import com.rasio.otc.infra.LocalOtcPayments;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.AdvertiseService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.OrderService;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Nonaktifkan iklan dan selesaikan pesanan sebelum mengubah tujuan pembayaran. */
@Aspect
@Component
public class UpdatePayAspect {
    @Autowired
    private LocaleMessageSourceService msService;
    @Autowired
    private AdvertiseService advertiseService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private LocalOtcPayments localPayments;

    @Before(value = "(execution(public * com.rasio.account.controller.ApproveController.bindBank(..)) || "
            + "execution(public * com.rasio.account.controller.ApproveController.updateBank(..))) && args(..,user)", argNames = "user")
    public void beforeBank(AuthMember user) {
        check(user);
    }

    @Before(value = "execution(public * com.rasio.account.controller.ApproveController.updateGoPay(..)) && args(user,..)", argNames = "user")
    public void beforeGoPay(AuthMember user) {
        if (localPayments.isGoPayEnabled()) check(user);
    }

    private void check(AuthMember user) {
        if (!orderService.getAllOrdering(user.getId()).isEmpty()) {
            throw new IllegalArgumentException(msService.getMessage("HAVE_ORDER_ING"));
        }
        if (!advertiseService.getAllPutOnAdvertis(user.getId()).isEmpty()) {
            throw new IllegalArgumentException(msService.getMessage("MUST_PUT_OFF_ALL_ADVERTISE"));
        }
    }
}

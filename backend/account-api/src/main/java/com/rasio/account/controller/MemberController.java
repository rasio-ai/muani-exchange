package com.rasio.account.controller;

import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.controller.BaseController;
import com.rasio.shared.entity.Coin;
import com.rasio.account.entity.LoginInfo;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.Sign;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.SignService;
import com.rasio.shared.util.MessageResult;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description:
 * @date 2019/5/49:30
 */
@RestController
@RequestMapping("member")
public class MemberController extends BaseController {
    @Autowired
    private MemberService memberService;
    @Autowired
    private SignService signService;
    @Autowired
    private MemberWalletService walletService;

    @Value("${person.promote.prefix:}")
    private String promotePrefix;
    
    //Check-in
    @PostMapping("sign-in")
    public MessageResult signIn(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        //Validasi kegiatan check-in, jenis aset, anggota, dan dompet anggota
        Assert.notNull(user, "The login timeout!");

        Sign sign = signService.fetchUnderway();
        Assert.notNull(sign, "The check-in activity is over!");

        Coin coin = sign.getCoin();
        Assert.isTrue(coin.getStatus() == CommonStatus.NORMAL, "coin disabled!");

        Member member = memberService.findOne(user.getId());
        Assert.notNull(member, "validate member id!");
        Assert.isTrue(member.getSignInAbility() == true, "Have already signed in!");

        MemberWallet memberWallet = walletService.findByCoinAndMember(coin, member);
        Assert.notNull(memberWallet, "Member wallet does not exist!");
        Assert.isTrue(memberWallet.getIsLock() == BooleanEnum.IS_FALSE, "Wallet locked!");

        //Peristiwa check-in
        memberService.signInIncident(member, memberWallet, sign);

        return success();
    }
    
    /**
     * Ambil informasi pengguna
     * @param user
     * @return
     */
    @PostMapping("my-info")
    public MessageResult myInfo(@SessionAttribute(SESSION_MEMBER) AuthMember user) {
        //Validasi kegiatan check-in, jenis aset, anggota, dan dompet anggota
        Assert.notNull(user, "Sesi masuk telah berakhir. Silakan masuk kembali.");

        Member member = memberService.findOne(user.getId());
        Assert.notNull(member, "Informasi masuk tidak valid.");

        Sign sign = signService.fetchUnderway();
        return success(LoginInfo.getLoginInfo(member, null, sign != null, promotePrefix));
    }

    @PostMapping("promotion-rank")
    public MessageResult getPromotionRank() {
    	
    	return null;
    }

}

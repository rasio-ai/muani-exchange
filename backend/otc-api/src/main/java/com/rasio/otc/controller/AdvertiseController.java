package com.rasio.otc.controller;

import com.rasio.shared.constant.AdvertiseControlStatus;
import com.rasio.shared.constant.AdvertiseLevel;
import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.PageModel;
import com.rasio.shared.entity.Advertise;
import com.rasio.shared.entity.Country;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.entity.QAdvertise;
import com.rasio.shared.entity.transform.AuthMember;
import com.rasio.shared.entity.transform.MemberAdvertiseDetail;
import com.rasio.shared.entity.transform.MemberAdvertiseInfo;
import com.rasio.shared.entity.transform.ScanAdvertise;
import com.rasio.shared.entity.transform.Special;
import com.rasio.shared.entity.transform.SpecialPage;
import com.rasio.shared.service.AdvertiseService;
import com.rasio.shared.service.CountryService;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.shared.service.MemberService;
import com.rasio.shared.service.MemberWalletService;
import com.rasio.shared.service.OtcCoinService;


import com.rasio.otc.coin.CoinExchangeFactory;
import com.rasio.otc.infra.LocalOtcPayments;

import com.rasio.shared.controller.BaseController;


import com.rasio.shared.exception.InformationExpiredException;
import com.rasio.otc.model.screen.AdvertiseScreen;

import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.util.BindingResultUtil;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.MessageResult;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import org.springframework.dao.DataAccessException;

import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.servlet4preview.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

import static com.rasio.shared.constant.PriceType.REGULAR;
import static com.rasio.shared.constant.SysConstant.SESSION_MEMBER;
import static com.rasio.shared.util.BigDecimalUtils.compare;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.*;


/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-12-08
 */
@RestController
@RequestMapping("/advertise")
@Slf4j
public class AdvertiseController extends BaseController {

    @Autowired
    private AdvertiseService advertiseService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private OtcCoinService otcCoinService;
    @Autowired
    private MemberWalletService memberWalletService;
    @Autowired
    private CoinExchangeFactory coins;
    @Autowired
    private LocaleMessageSourceService msService;
    @Autowired
    private CountryService countryService;
    @Autowired
    private LocalOtcPayments localPayments;

    @InitBinder("advertise")
    public void bindAdvertise(WebDataBinder binder) {
        binder.setAllowedFields("id", "advertiseType", "country", "country.zhName", "coin", "coin.id", "priceType", "price",
                "premiseRate", "minLimit", "maxLimit", "number", "timeLimit", "remark", "auto", "autoword", "limitMoney");
        binder.setAutoGrowCollectionLimit(0);
    }

    /** Buat iklan OTC IDR dalam status belum tayang. */
    @RequestMapping(value = "create")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult create(@Valid Advertise advertise, BindingResult bindingResult,
                                @SessionAttribute(SESSION_MEMBER) AuthMember member,
                                @RequestParam(value = "pay[]") String[] pay, String jyPassword) throws Exception {
        MessageResult result = BindingResultUtil.validate(bindingResult);
        if (result != null) {
            return result;
        }
        Assert.notEmpty(pay, msService.getMessage("MISSING_PAY"));
        Assert.hasText(jyPassword, msService.getMessage("MISSING_JYPASSWORD"));
        Assert.isNull(advertise.getId(), msService.getMessage("PARAMETER_ERROR"));
        Member member1 = memberService.findOne(member.getId());
        Assert.isTrue(LocalOtcPayments.verifiedRecipient(member1), msService.getMessage("NO_REALNAME"));
        Assert.isTrue(member1.getMemberLevel() == MemberLevelEnum.IDENTIFICATION, msService.getMessage("NO_BUSINESS"));
        String mbPassword = member1.getJyPassword();
        Assert.hasText(mbPassword, msService.getMessage("NO_SET_JYPASSWORD"));
        Assert.isTrue(Md5.md5Digest(jyPassword + member1.getSalt()).toLowerCase().equals(mbPassword), msService.getMessage("ERROR_JYPASSWORD"));
        Country country = requireIdrCountry(advertise);
        AdvertiseType advertiseType = advertise.getAdvertiseType();
        advertise.setPayMode(checkPayMode(pay, advertiseType, member1));
        Assert.isTrue(advertise.getCoin() != null && advertise.getCoin().getId() != null, msService.getMessage("PARAMETER_ERROR"));
        OtcCoin otcCoin = otcCoinService.findOne(advertise.getCoin().getId());
        checkTerms(advertise);
        checkAmount(advertiseType, advertise, otcCoin, member1);
        advertise.setCountry(country);
        advertise.setCoin(otcCoin);
        advertise.setLevel(AdvertiseLevel.ORDINARY);
        advertise.setStatus(AdvertiseControlStatus.PUT_OFF_SHELVES);
        advertise.setDealAmount(BigDecimal.ZERO);
        advertise.setRemainAmount(advertise.getNumber());
        advertise.setMember(member1);
        Advertise ad = advertiseService.saveAdvertise(advertise);
        if (ad != null) {
            return MessageResult.success(msService.getMessage("CREATE_SUCCESS"));
        } else {
            return MessageResult.error(msService.getMessage("CREATE_FAILED"));
        }
    }

    /**
     * Semua iklan milik akun
     *
     * @param shiroUser
     * @return
     */
    @RequestMapping(value = "all")
    public MessageResult allNormal(
            PageModel pageModel,
            @SessionAttribute(SESSION_MEMBER) AuthMember shiroUser, HttpServletRequest request) {
        BooleanExpression eq = QAdvertise.advertise.member.id.eq(shiroUser.getId()).
                and(QAdvertise.advertise.status.ne(AdvertiseControlStatus.TURNOFF));;
        if(request.getParameter("status") != null){
            eq.and(QAdvertise.advertise.status.eq(AdvertiseControlStatus.valueOf(request.getParameter("status"))));
        }
        Page<Advertise> all = advertiseService.findAll(eq, pageModel.getPageable());
        return success(all);
    }

    /**
     * Semua iklan milik akun
     *
     * @param
     * @return
     */
    @RequestMapping(value = "self/all")
    public MessageResult self(
            AdvertiseScreen screen,
            PageModel pageModel,
            @SessionAttribute(SESSION_MEMBER) AuthMember shiroUser) {
        //Batasi pencarian ke akun dalam sesi.
        Predicate predicate = screen.getPredicate(QAdvertise.advertise.member.id.eq(shiroUser.getId()));
        Page<Advertise> all = advertiseService.findAll(predicate, pageModel.getPageable());
        return success(all);
    }

    /**
     * Detail iklan
     *
     * @param id
     * @return
     */
    @RequestMapping(value = "detail")
    public MessageResult detail(Long id, @SessionAttribute(SESSION_MEMBER) AuthMember shiroUser) {
        MemberAdvertiseDetail advertise = advertiseService.findOne(id, shiroUser.getId());
        if (advertise == null) return MessageResult.error(msService.getMessage("PARAMETER_ERROR"));
        if (LocalOtcPayments.isIndonesianIdr(advertise.getCountry())) advertise.setMarketPrice(coins.get(advertise.getCoinUnit()));
        MessageResult result = MessageResult.success();
        result.setData(advertise);
        return result;
    }

    /**
     * Ubah iklan
     *
     * @param advertise Iklan {@link Advertise}
     * @return {@link MessageResult}
     */
    @RequestMapping(value = "update")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult update(
            @Valid Advertise advertise,
            BindingResult bindingResult,
            @SessionAttribute(SESSION_MEMBER) AuthMember shiroUser,
            @RequestParam(value = "pay[]") String[] pay, String jyPassword) throws Exception {
        MessageResult result = BindingResultUtil.validate(bindingResult);
        if (result != null) {
            return result;
        }

        Assert.notEmpty(pay, msService.getMessage("MISSING_PAY"));
        Assert.notNull(advertise.getId(), msService.getMessage("UPDATE_FAILED"));
        Assert.hasText(jyPassword, msService.getMessage("MISSING_JYPASSWORD"));

        Member member = memberService.findOne(shiroUser.getId());
        Assert.isTrue(LocalOtcPayments.verifiedRecipient(member), msService.getMessage("NO_REALNAME"));
        Assert.isTrue(Md5.md5Digest(jyPassword + member.getSalt()).toLowerCase().equals(member.getJyPassword()), msService.getMessage("ERROR_JYPASSWORD"));
        Advertise old = advertiseService.find(advertise.getId(), shiroUser.getId());
        Assert.notNull(old, msService.getMessage("UPDATE_FAILED"));
        Assert.isTrue(old.getStatus() == AdvertiseControlStatus.PUT_OFF_SHELVES, msService.getMessage("AFTER_OFF_SHELVES"));
        Assert.isTrue(LocalOtcPayments.isIndonesianIdr(old.getCountry()), "Buat iklan IDR baru; nominal iklan lama tidak dikonversi.");
        Country country = requireIdrCountry(advertise);
        Assert.isTrue(old.getCountry().getZhName().equals(country.getZhName())
                && old.getAdvertiseType() == advertise.getAdvertiseType(), msService.getMessage("PARAMETER_ERROR"));
        advertise.setPayMode(checkPayMode(pay, old.getAdvertiseType(), member));
        checkTerms(advertise);
        checkAmount(old.getAdvertiseType(), advertise, old.getCoin(), member);
        Advertise ad = advertiseService.modifyAdvertise(advertise, old);
        if (ad != null) {
            return MessageResult.success(msService.getMessage("UPDATE_SUCCESS"));
        } else {
            return MessageResult.error(msService.getMessage("UPDATE_FAILED"));
        }
    }


    /**
     * Tayangkan iklan
     *
     * @param id
     * @return
     */
    @RequestMapping(value = "/on/shelves")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult putOnShelves(long id, @SessionAttribute(SESSION_MEMBER) AuthMember authMember) throws InformationExpiredException {
        Advertise advertise = advertiseService.find(id, authMember.getId());
        Assert.isTrue(advertise != null, msService.getMessage("PUT_ON_SHELVES_FAILED"));
        Assert.isTrue(advertise.getStatus() == AdvertiseControlStatus.PUT_OFF_SHELVES, msService.getMessage("PUT_ON_SHELVES_FAILED"));
        Member advertiser = advertise.getMember();
        Assert.isTrue(LocalOtcPayments.verifiedRecipient(advertiser), msService.getMessage("NO_REALNAME"));
        localPayments.requireAdDestinations(localPayments.adModes(advertise), advertise.getAdvertiseType(), advertiser);
        checkTerms(advertise);
        OtcCoin otcCoin = advertise.getCoin();
        Assert.isTrue(otcCoin != null && otcCoin.getStatus() == CommonStatus.NORMAL, msService.getMessage("PARAMETER_ERROR"));
        if (advertise.getAdvertiseType() == AdvertiseType.SELL) {
            MemberWallet memberWallet = memberWalletService.findByOtcCoinAndMemberId(otcCoin, authMember.getId());
            Assert.isTrue(memberWallet != null && compare(memberWallet.getBalance(), advertise.getNumber()), msService.getMessage("INSUFFICIENT_BALANCE"));
            Assert.isTrue(advertise.getNumber().compareTo(otcCoin.getSellMinAmount()) >= 0, msService.getMessage("SELL_NUMBER_MIN") + otcCoin.getSellMinAmount());
            MessageResult result = memberWalletService.freezeBalance(memberWallet, advertise.getNumber());
            if (result.getCode() != 0) {
                throw new InformationExpiredException("Information Expired");
            }
        } else {
            Assert.isTrue(advertise.getNumber().compareTo(otcCoin.getBuyMinAmount()) >= 0, msService.getMessage("BUY_NUMBER_MIN") + otcCoin.getBuyMinAmount());
        }
        advertise.setRemainAmount(advertise.getNumber());
        advertise.setStatus(AdvertiseControlStatus.PUT_ON_SHELVES);
        return MessageResult.success(msService.getMessage("PUT_ON_SHELVES_SUCCESS"));
    }

    /**
     * Hentikan penayangan iklan
     *
     * @param id
     * @return
     */
    @RequestMapping(value = "/off/shelves")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult putOffShelves(long id, @SessionAttribute(SESSION_MEMBER) AuthMember authMember) throws InformationExpiredException {
        Advertise advertise = advertiseService.find(id, authMember.getId());
        Assert.isTrue(advertise != null, msService.getMessage("PUT_OFF_SHELVES_FAILED"));
        Assert.isTrue(advertise.getStatus().equals(AdvertiseControlStatus.PUT_ON_SHELVES), msService.getMessage("PUT_OFF_SHELVES_FAILED"));
        OtcCoin otcCoin = advertise.getCoin();
        if (advertise.getAdvertiseType().equals(AdvertiseType.SELL)) {
            MemberWallet memberWallet = memberWalletService.findByOtcCoinAndMemberId(otcCoin, authMember.getId());
            MessageResult result = memberWalletService.thawBalance(memberWallet, advertise.getRemainAmount());
            if (result.getCode() != 0) {
                throw new InformationExpiredException("Information Expired");
            }
        }
        int ret = advertiseService.putOffShelves(advertise.getId(), advertise.getRemainAmount());
        if (!(ret > 0)) {
            throw new InformationExpiredException("Information Expired");
        }
       /* advertise.setNumber(BigDecimal.ZERO);
        advertise.setRemainAmount(BigDecimal.ZERO);
        advertise.setStatus(AdvertiseControlStatus.PUT_OFF_SHELVES);*/
        return MessageResult.success(msService.getMessage("PUT_OFF_SHELVES_SUCCESS"));
    }


    /**
     * Hapus iklan
     *
     * @param id
     * @return
     */
    @RequestMapping(value = "delete")
    @Transactional(rollbackFor = Exception.class)
    public MessageResult delete(Long id, @SessionAttribute(SESSION_MEMBER) AuthMember shiroUser) {
        Advertise advertise = advertiseService.find(id, shiroUser.getId());
        Assert.notNull(advertise, msService.getMessage("DELETE_ADVERTISE_FAILED"));
        Assert.isTrue(advertise.getStatus().equals(AdvertiseControlStatus.PUT_OFF_SHELVES), msService.getMessage("DELETE_AFTER_OFF_SHELVES"));
        advertise.setStatus(AdvertiseControlStatus.TURNOFF);
        return MessageResult.success(msService.getMessage("DELETE_ADVERTISE_SUCCESS"));
    }


    /**
     * Daftar iklan unggulan
     *
     * @return
     */
    @RequestMapping(value = "excellent")
    public MessageResult allExcellentAdvertise(AdvertiseType advertiseType) throws Exception {
        Assert.notNull(advertiseType, msService.getMessage("PARAMETER_ERROR"));
        List<Map<String, String>> marketPrices = new ArrayList<>();
        for (Map<String, String> coin : otcCoinService.getAllNormalCoin()) {
            Map<String, String> quote = new HashMap<>(2);
            String unit = coin.get("unit");
            quote.put("name", unit);
            BigDecimal rate = coins.get(unit);
            quote.put("price", rate == null ? null : rate.toPlainString());
            marketPrices.add(quote);
        }
        List<ScanAdvertise> list = advertiseService.getAllExcellentAdvertise(advertiseType, marketPrices, localPayments.isGoPayEnabled());
        MessageResult messageResult = MessageResult.success();
        messageResult.setData(list);
        return messageResult;
    }

    /**
     * Daftar iklan dengan paginasi
     *
     * @param pageNo
     * @param pageSize
     * @return
     */
    @RequestMapping(value = "page")
    public MessageResult queryPageAdvertise(@RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,
                                            @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize,
                                            Long id, AdvertiseType advertiseType,
                                            @RequestParam(value = "isCertified", defaultValue = "0") Integer isCertified) throws SQLException, DataAccessException {
        OtcCoin otcCoin = otcCoinService.findOne(id);
        return page(pageNo, pageSize, otcCoin, advertiseType, isCertified);
    }

    @RequestMapping(value = "page-by-unit")
    public MessageResult queryPageAdvertiseByUnit(@RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,
                                                  @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize,
                                                  String unit, AdvertiseType advertiseType,
                                                  @RequestParam(value = "isCertified", defaultValue = "0") Integer isCertified) throws SQLException, DataAccessException {
        OtcCoin otcCoin = otcCoinService.findByUnit(unit);
        Assert.notNull(otcCoin, "validate otcCoin unit!");
        return page(pageNo, pageSize, otcCoin, advertiseType, isCertified);
    }

    private MessageResult page(int pageNo, int pageSize, OtcCoin coin, AdvertiseType type, int certified) throws SQLException, DataAccessException {
        Assert.isTrue(coin != null && coin.getStatus() == CommonStatus.NORMAL && type != null
                && pageNo > 0 && pageSize > 0 && pageSize <= 100, msService.getMessage("PARAMETER_ERROR"));
        return success(advertiseService.paginationAdvertise(pageNo, pageSize, coin, type, coins.get(coin.getUnit()),
                certified, localPayments.isGoPayEnabled()));
    }

    @RequestMapping(value = "member", method = RequestMethod.POST)
    public MessageResult memberAdvertises(String name) {
        Member member = memberService.findByUsername(name);
        if (member != null) {
            MemberAdvertiseInfo memberAdvertise = advertiseService.getMemberAdvertise(member, coins.getCoins(), localPayments.isGoPayEnabled());
            MessageResult result = MessageResult.success();
            result.setData(memberAdvertise);
            return result;
        } else {
            return MessageResult.error(msService.getMessage("MEMBER_NOT_EXISTS"));
        }
    }

    private Country requireIdrCountry(Advertise advertise) {
        Country supplied = advertise.getCountry();
        Assert.isTrue(supplied != null && supplied.getZhName() != null, msService.getMessage("PARAMETER_ERROR"));
        Country country = countryService.findOne(supplied.getZhName());
        Assert.isTrue(LocalOtcPayments.isIndonesianIdr(country), "OTC hanya mendukung Rupiah Indonesia (IDR).");
        return country;
    }

    private String checkPayMode(String[] pay, AdvertiseType type, Member advertiser) {
        Set<String> modes = localPayments.requireModes(pay);
        localPayments.requireAdDestinations(modes, type, advertiser);
        return String.join(",", modes);
    }

    private void checkTerms(Advertise ad) {
        if (ad.getAuto() == null) ad.setAuto(BooleanEnum.IS_FALSE);
        Assert.isTrue(ad.getAdvertiseType() != null && ad.getPriceType() != null
                && LocalOtcPayments.positiveDecimal(ad.getNumber(), 8)
                && LocalOtcPayments.positiveDecimal(ad.getMinLimit(), 2)
                && LocalOtcPayments.positiveDecimal(ad.getMaxLimit(), 2)
                && compare(ad.getMaxLimit(), ad.getMinLimit())
                && ad.getTimeLimit() != null && ad.getTimeLimit() > 0
                && (ad.getPriceType() == REGULAR ? LocalOtcPayments.positiveDecimal(ad.getPrice(), 2)
                    : ad.getPremiseRate() != null && ad.getPremiseRate().compareTo(BigDecimal.valueOf(-100)) > 0
                        && LocalOtcPayments.fitsDecimal(ad.getPremiseRate(), 6)), msService.getMessage("PARAMETER_ERROR"));
    }

    private void checkAmount(AdvertiseType advertiseType, Advertise advertise, OtcCoin otcCoin, Member member) {
        Assert.isTrue(otcCoin != null && otcCoin.getStatus() == CommonStatus.NORMAL, msService.getMessage("PARAMETER_ERROR"));
        if (advertiseType == AdvertiseType.SELL) {
            Assert.isTrue(compare(advertise.getNumber(), otcCoin.getSellMinAmount()), msService.getMessage("SELL_NUMBER_MIN") + otcCoin.getSellMinAmount());
            MemberWallet memberWallet = memberWalletService.findByOtcCoinAndMemberId(otcCoin, member.getId());
            Assert.isTrue(memberWallet != null && compare(memberWallet.getBalance(), advertise.getNumber()), msService.getMessage("INSUFFICIENT_BALANCE"));
        } else {
            Assert.isTrue(compare(advertise.getNumber(), otcCoin.getBuyMinAmount()), msService.getMessage("BUY_NUMBER_MIN") + otcCoin.getBuyMinAmount());
        }
    }

    /**
     * Daftar sepuluh iklan terbaru
     * TODO Optimalkan pencarian
     */
    @RequestMapping(value = "newest")
    public MessageResult queryNewest() throws Exception {
        Special<ScanAdvertise> list = advertiseService.getLatestAdvertise(localPayments.isGoPayEnabled());
        List<ScanAdvertise> visible = new ArrayList<>();
        if (list.getContext() != null) {
            for (ScanAdvertise ad : list.getContext()) {
                OtcCoin coin = otcCoinService.findOne(ad.getCoinId());
                if (coin == null || coin.getStatus() != CommonStatus.NORMAL) continue;
                if (ad.getPremiseRate() != null) {
                    BigDecimal market = coins.get(coin.getUnit());
                    if (market == null) continue;
                    ad.setPrice(BigDecimalUtils.mulRound(market, BigDecimalUtils.rate(ad.getPremiseRate()), 2));
                }
                if (ad.getPrice() == null || ad.getPrice().signum() <= 0) continue;
                ad.setUnit(coin.getUnit());
                ad.setCoinName(coin.getName());
                ad.setCoinNameCn(coin.getNameCn());
                visible.add(ad);
            }
        }
        list.setContext(visible);
        return success(list);
    }
}

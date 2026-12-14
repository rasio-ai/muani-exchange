package com.rasio.shared.service;

import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberSignRecord;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.QMember;
import com.rasio.shared.entity.Sign;

import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.dao.MemberDao;
import com.rasio.shared.dao.MemberSignRecordDao;
import com.rasio.shared.dao.MemberTransactionDao;

import com.rasio.shared.exception.AuthenticationException;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.PageResult;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.util.Md5;
import com.rasio.shared.util.OperatorPassword;
import org.springframework.beans.factory.annotation.Value;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;

import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.rasio.shared.constant.TransactionType.ACTIVITY_AWARD;

import java.util.ArrayList;
import java.util.List;

@Service
public class MemberService extends BaseService {

    @Autowired
    private MemberDao memberDao;

    @Autowired
    private MemberSignRecordDao signRecordDao;

    @Autowired
    private MemberTransactionDao transactionDao;
    @Autowired
    private LocaleMessageSourceService messageSourceService;

    @Value("${muani.auth.operator-only:false}")
    private boolean operatorOnly;

    /**
     * Objek kriteria kueri; paginasi diterapkan jika pageNo dan pageSize sama-sama disertakan
     *
     * @param booleanExpressionList
     * @param pageNo
     * @param pageSize
     * @return
     */
    @Transactional(readOnly = true)
    public PageResult<Member> queryWhereOrPage(List<BooleanExpression> booleanExpressionList, Integer pageNo, Integer pageSize) {
        List<Member> list;
        JPAQuery<Member> jpaQuery = queryFactory.selectFrom(QMember.member)
                .where(booleanExpressionList.toArray(new BooleanExpression[booleanExpressionList.size()]));
        jpaQuery.orderBy(QMember.member.id.desc());
        if (pageNo != null && pageSize != null) {
            list = jpaQuery.offset((pageNo - 1) * pageSize).limit(pageSize).fetch();
        } else {
            list = jpaQuery.fetch();
        }
        return new PageResult<>(list, jpaQuery.fetchCount());
    }

    public Member save(Member member) {
        return memberDao.save(member);
    }

    public Member saveAndFlush(Member member) {
        return memberDao.saveAndFlush(member);
    }

    @Transactional(rollbackFor = Exception.class)
    public Member loginWithToken(String token, String ip, String device) {
        if (StringUtils.isBlank(token)) {
            return null;
        }
        //Member mr = memberDao.findMemberByTokenAndTokenExpireTimeAfter(token,new Date());
        Member mr = memberDao.findMemberByToken(token);
        return mr;
    }

    public Member login(String username, String password) throws Exception {
        Member member = memberDao.findMemberByMobilePhoneOrEmail(username, username);
        if (member == null || !(operatorOnly || member.getPassword().startsWith(OperatorPassword.PREFIX)
                ? OperatorPassword.matches(password, member.getPassword())
                : Md5.md5Digest(password + member.getSalt()).toLowerCase(java.util.Locale.ROOT).equals(member.getPassword()))) {
            throw new AuthenticationException(messageSourceService.getMessage("USER_PASSWORD_ERROR"));
        } else if (member.getStatus().equals(CommonStatus.ILLEGAL)) {
            throw new AuthenticationException("ACCOUNT_ACTIVATION_DISABLED");
        }
        return member;
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description
     * @date 2019/12/25 18:42
     */
    public Member findOne(Long id) {
        return memberDao.findOne(id);
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Cari semua anggota
     * @date 2019/12/25 18:43
     */
    @Override
    public List<Member> findAll() {
        return memberDao.findAll();
    }

    public List<Member> findPromotionMember(Long id) {
        return memberDao.findAllByInviterId(id);
    }

    public Page<Member> findPromotionMemberPage(Integer pageNo, Integer pageSize,Long id){
        Sort orders = Criteria.sortStatic("id");
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);

        Criteria<Member> specification = new Criteria<Member>();
        specification.add(Restrictions.eq("inviterId", id, false));
        return memberDao.findAll(specification, pageRequest);
    }

    /**
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     * @description Paginasi
     * @date 2019/1/12 15:35
     */
    public Page<Member> page(Integer pageNo, Integer pageSize, CommonStatus status) {
        //Cara pengurutan (untuk urutan menurun, gunakan Criteria.sort("id","createTime.desc") ) //Parameter berupa nama field pada kelas entitas
        Sort orders = Criteria.sortStatic("id");
        //Parameter paginasi
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);
        //Kriteria kueri
        Criteria<Member> specification = new Criteria<Member>();
        specification.add(Restrictions.eq("status", status, false));
        return memberDao.findAll(specification, pageRequest);
    }

    public Page<Member> findByPage(Integer pageNo, Integer pageSize) {
        //Cara pengurutan (untuk urutan menurun, gunakan Criteria.sort("id","createTime.desc") ) //Parameter berupa nama field pada kelas entitas
        Sort orders = Criteria.sortStatic("id");
        //Parameter paginasi
        PageRequest pageRequest = new PageRequest(pageNo, pageSize, orders);
        //Kriteria kueri
        Criteria<Member> specification = new Criteria<Member>();
        return memberDao.findAll(specification, pageRequest);
    }

    public boolean emailIsExist(String email) {
        List<Member> list = memberDao.getAllByEmailEquals(email);
        return list.size() > 0 ? true : false;
    }

    public boolean usernameIsExist(String username) {
        return memberDao.getAllByUsernameEquals(username).size() > 0 ? true : false;
    }

    public boolean phoneIsExist(String phone) {
        return memberDao.getAllByMobilePhoneEquals(phone).size() > 0 ? true : false;
    }

    public Member findByUsername(String username) {
        return memberDao.findByUsername(username);
    }

    public Member findByEmail(String email) {
        return memberDao.findMemberByEmail(email);
    }

    public Member findByPhone(String phone) {
        return memberDao.findMemberByMobilePhone(phone);
    }

    public Page<Member> findAll(Predicate predicate, Pageable pageable) {
        return memberDao.findAll(predicate, pageable);
    }

    public String findUserNameById(long id) {
        return memberDao.findUserNameById(id);
    }

    //Peristiwa check-in
    @Transactional(rollbackFor = Exception.class)
    public void signInIncident(Member member, MemberWallet memberWallet, Sign sign) {
        member.setSignInAbility(false);//Tidak dapat lagi melakukan check-in
        memberWallet.setBalance(BigDecimalUtils.add(memberWallet.getBalance(), sign.getAmount()));//Penghasilan dari check-in

        // Riwayat check-in
        signRecordDao.save(new MemberSignRecord(member, sign));
        //Rincian tagihan
        MemberTransaction memberTransaction = new MemberTransaction();
        memberTransaction.setMemberId(member.getId());
        memberTransaction.setAmount(sign.getAmount());
        memberTransaction.setType(ACTIVITY_AWARD);
        memberTransaction.setSymbol(sign.getCoin().getUnit());
        transactionDao.save(memberTransaction);
    }

    //Atur ulang check-in anggota
    public void resetSignIn() {
        memberDao.resetSignIn();
    }

    public void updateCertifiedBusinessStatusByIdList(List<Long> idList) {
        memberDao.updateCertifiedBusinessStatusByIdList(idList, CertifiedBusinessStatus.DEPOSIT_LESS);
    }

    /**
     * Periksa apakah kode verifikasi ada
     * @param promotion
     * @return
     */
    public boolean userPromotionCodeIsExist(String promotion) {
        return memberDao.getAllByPromotionCodeEquals(promotion).size() > 0 ? true : false;
    }

    public Long getMaxId() {
        return memberDao.getMaxId();
    }

    public Member findMemberByPromotionCode(String code) {
        return memberDao.findMemberByPromotionCode(code);
    }

    public List<Member> findSuperPartnerMembersByIds(String uppers) {
        String[] idss = uppers.split(",");
        List<Long> ids = new ArrayList<>();
        for(String id:idss){
            ids.add(Long.parseLong(id));
        }
        return memberDao.findSuperPartnerMembersByIds(ids);
    }
    public List<Member> findAllByIds(String uppers) {
        String[] idss = uppers.split(",");
        List<Long> ids = new ArrayList<>();
        for(String id:idss){
            ids.add(Long.parseLong(id));
        }
        return memberDao.findAllByIds(ids);
    }

    public void updatePromotionCode(Long id, String promotionCode) {
        memberDao.updatePromotionCode(id,promotionCode);
    }
}

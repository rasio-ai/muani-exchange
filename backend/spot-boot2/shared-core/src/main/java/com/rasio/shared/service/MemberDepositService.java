package com.rasio.shared.service;

import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.MemberDeposit;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.QMember;
import com.rasio.shared.entity.QMemberDeposit;

import com.rasio.shared.constant.PageModel;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.dao.CoinDao;
import com.rasio.shared.dao.MemberDao;
import com.rasio.shared.dao.MemberDepositDao;
import com.rasio.shared.dao.MemberWalletDao;

import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.service.Base.TopBaseService;
import com.rasio.shared.util.MessageResult;
import com.rasio.shared.util.PredicateUtils;
import com.rasio.shared.vendor.provider.SMSProvider;
import com.rasio.shared.vo.MemberDepositVO;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Service
public class MemberDepositService extends BaseService<MemberDeposit> {

    @Autowired
    private MemberDepositDao memberDepositDao ;
    @Autowired
    private MemberWalletDao memberWalletDao;
    @Autowired
    private MemberTransactionService transactionService;
    @Autowired
    private MemberDao memberDao;
    @Autowired
    private CoinDao coinDao;
//    @Autowired
//    private SMSProvider smsProvider;

    public Page<MemberDepositVO> page(List<BooleanExpression> predicates,PageModel pageModel){
        JPAQuery<MemberDepositVO> query = queryFactory.select(Projections.fields(MemberDepositVO.class,
                QMemberDeposit.memberDeposit.id.as("id"),
                QMember.member.username,
                QMember.member.id.as("memberId"),
                QMemberDeposit.memberDeposit.address,
                QMemberDeposit.memberDeposit.amount,
                QMemberDeposit.memberDeposit.status.as("status"),
                QMemberDeposit.memberDeposit.createTime.as("createTime"),
                QMemberDeposit.memberDeposit.unit)).from(QMember.member,QMemberDeposit.memberDeposit)
                .where(predicates.toArray(new BooleanExpression[predicates.size()]));
        List<OrderSpecifier> orderSpecifiers = pageModel.getOrderSpecifiers();
        query.orderBy(orderSpecifiers.toArray(new OrderSpecifier[orderSpecifiers.size()])) ;
        long total = query.fetchCount() ;
        query.offset(pageModel.getPageSize()*(pageModel.getPageNo()-1)).limit(pageModel.getPageSize());
        List<MemberDepositVO> list = query.fetch() ;
        return new PageImpl<MemberDepositVO>(list,pageModel.getPageable(),total);
    }

    public Long getMaxId() {
    	return memberDepositDao.getMaxId();
    }

    public void audit(Long id, Integer status) {
        MemberDeposit deposit = memberDepositDao.findById(id).orElse(null);
        if(deposit.getStatus()==0){
            deposit.setStatus(status);
            memberDepositDao.save(deposit);
            if(status==1){
                //Tambah saldo
                Coin coin = coinDao.findByUnit(deposit.getUnit());
                MemberWallet wallet = memberWalletDao.getMemberWalletByCoinAndMemberId(coin.getName(), deposit.getMemberId());
                if (wallet == null) {
//                    return new MessageResult(500, "wallet cannot be null");
                    return;
                }
                if (deposit.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                    return;
//                    return new MessageResult(500, "amount must large then 0");
                }
                // Untuk setoran ERC20 USDT, tambahkan jumlah setoran ke saldo USDT
//                if(coin.getUnit().equals("EUSDT")) {
//                    MemberWallet walletShadow = findByCoinUnitAndMemberId("USDT", wallet.getMemberId());
//                    walletShadow.setBalance(walletShadow.getBalance().add(amount));
//                }else {
                    wallet.setBalance(wallet.getBalance().add(deposit.getAmount())); // Tambah saldo pengguna
//                }

                MemberTransaction transaction = new MemberTransaction();
                transaction.setAmount(deposit.getAmount());
                transaction.setSymbol(wallet.getCoin().getUnit());
                transaction.setAddress(wallet.getAddress());
                transaction.setMemberId(wallet.getMemberId());
                transaction.setType(TransactionType.RECHARGE);
                transaction.setFee(BigDecimal.ZERO);
                transaction.setDiscountFee("0");
                transaction.setRealFee("0");
                transaction.setCreateTime(new Date());
                transactionService.save(transaction);
                //Hapus notifikasi SMS untuk sementara
//                Member mRes = memberDao.findOne(wallet.getMemberId());
//                if(mRes != null ) {
//                    try {
//                        smsProvider.sendCustomMessage(mRes.getMobilePhone(), "Yth. pengguna, selamat! Setoran "+ wallet.getCoin().getUnit() + " Anda berhasil. Jumlah setoran: " + amount.stripTrailingZeros().toPlainString());
//                    } catch (Exception e) {
//                        e.printStackTrace();
//                    }
//                }
            }
        }
    }

    public void add(Long memberId,BigDecimal amount,String unit) {
        MemberDeposit deposit = new MemberDeposit();
//        deposit.setAddress(address);
        deposit.setAmount(amount);
        deposit.setStatus(0);
        deposit.setMemberId(memberId);
        deposit.setUnit(unit);
        memberDepositDao.save(deposit);
    }

    public Integer countNotHandle() {
       List list = this.memberDepositDao.findAllByStatus(0);
       if(list!=null){
           return list.size();
       }else {
           return 0;
       }
    }
}

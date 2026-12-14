package com.rasio.shared.service;

import static com.rasio.shared.entity.QCtcOrder.ctcOrder;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import com.rasio.shared.dao.CtcOrderDao;
import com.rasio.shared.entity.CtcOrder;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.DateUtil;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.jpa.impl.JPAQuery;

@Service
public class CtcOrderService extends BaseService {
	@Autowired
    private CtcOrderDao ctcOrderDao;

    @Autowired
    private MemberWalletService memberWalletService;

    // Urutan kunci CTC: pesanan, mitra (jika perlu), lalu dompet.
    @Transactional(propagation = Propagation.MANDATORY)
    public CtcOrder findForUpdate(Long id) {
        return ctcOrderDao.findForUpdate(id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSettlement(Long acceptorId, Long walletId, CtcOrder order) {
        Assert.isTrue(order.getDirection() == 0 || order.getDirection() == 1, "Jenis pesanan CTC tidak valid.");
        boolean buy = order.getDirection() == 0;
        boolean idr = CtcOrder.FIAT_IDR.equals(order.getFiatCurrency());
        Assert.isTrue(idr || order.getFiatCurrency() == null, "Mata uang pesanan CTC tidak didukung.");
        BigDecimal amount = order.getAmount();
        BigDecimal money = order.getMoney();
        Assert.isTrue(amount != null && amount.signum() > 0 && money != null && money.signum() > 0,
                "Nominal pesanan CTC tidak valid.");
        // Simpan penambahan di SQL agar dua pesanan untuk mitra yang sama tidak saling menimpa.
        String usdt = buy ? "usdtOut" : "usdtIn";
        String fiat = idr ? (buy ? "idrIn" : "idrOut") : (buy ? "cnyIn" : "cnyOut");
        int updated = entityManager.createQuery("update CtcAcceptor set " + usdt + " = coalesce(" + usdt
                        + ", 0) + :amount, " + fiat + " = coalesce(" + fiat + ", 0) + :money where id = :id")
                .setParameter("amount", amount).setParameter("money", money)
                .setParameter("id", acceptorId).executeUpdate();
        Assert.isTrue(updated == 1, "Penghitung mitra CTC tidak dapat diperbarui.");
        String delta = buy ? "balance = balance + :amount" : "frozenBalance = frozenBalance - :amount";
        Assert.isTrue(updateWallet(walletId, amount, delta, buy ? "" : " and frozenBalance >= :amount"),
                "Saldo dompet tidak dapat diperbarui.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean freezeSale(Long walletId, BigDecimal amount) {
        return updateWallet(walletId, amount, "balance = balance - :amount, frozenBalance = frozenBalance + :amount",
                " and balance >= :amount");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean thawSale(Long walletId, BigDecimal amount) {
        return updateWallet(walletId, amount, "balance = balance + :amount, frozenBalance = frozenBalance - :amount",
                " and frozenBalance >= :amount");
    }

    private boolean updateWallet(Long walletId, BigDecimal amount, String delta, String guard) {
        // Tolak penyimpanan entitas dompet dengan saldo sebelum transaksi CTC.
        return walletId != null && amount != null && amount.signum() > 0
                && entityManager.createQuery("update MemberWallet set version = version + 1, " + delta + " where id = :id" + guard)
                        .setParameter("amount", amount).setParameter("id", walletId).executeUpdate() == 1;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean cancelExpiredOrder(Long id) {
        CtcOrder order = findForUpdate(id);
        if (order == null) {
            return false;
        }
        Date since;
        if (order.getStatus() == 0) {
            since = order.getCreateTime();
        } else if (order.getStatus() == 1 && order.getDirection() == 0) {
            since = order.getConfirmTime();
        } else {
            return false;
        }
        Date now = DateUtil.getCurrentDate();
        if (since == null || now.getTime() - since.getTime() <= 2_100_000L) {
            return false;
        }
        if (order.getDirection() == 1) {
            if (order.getMember() == null || order.getUnit() == null) return false;
            MemberWallet wallet = memberWalletService.findByCoinUnitAndMemberId(order.getUnit(), order.getMember().getId());
            if (wallet == null || !thawSale(wallet.getId(), order.getAmount())) {
                return false;
            }
        }
        order.setStatus(4);
        order.setCancelReason("Dibatalkan otomatis karena batas waktu terlewati.");
        order.setCancelTime(now);
        ctcOrderDao.saveAndFlush(order);
        return true;
    }
	
	public CtcOrder findOne(Long id) {
		return ctcOrderDao.findOne(id);
	}
	
    public CtcOrder save(CtcOrder order) {
        return ctcOrderDao.save(order);
    }

    public CtcOrder saveAndFlush(CtcOrder order) {
        return ctcOrderDao.saveAndFlush(order);
    }
    
    public List<CtcOrder> findAllByStatus(int status) {
        return ctcOrderDao.findAllByStatus(status);
    }

    public boolean hasTooManyPendingOrders() {
        return queryFactory.select(ctcOrder.id).from(ctcOrder).where(ctcOrder.status.lt(3)).limit(11).fetch().size() == 11;
    }
    
    public List<CtcOrder> findAllByMemberAndStatus(Member member, int status) {
        return ctcOrderDao.findAllByMemberAndStatus(member, status);
    }
    
    public CtcOrder findById(Long id) {
        return ctcOrderDao.findOne(id);
    }
    
    public List<CtcOrder> findAllByIdAndMember(Long id, Member member) {
    	return ctcOrderDao.findAllByIdAndMember(id, member);
    }
    
    public Page<CtcOrder> findAll(Predicate predicate, Pageable pageable){
    	return ctcOrderDao.findAll(predicate, pageable);
    }
    
    public Page<CtcOrder> queryByMember(Member member, Integer pageNo, Integer pageSize){
        Sort orders = Criteria.sortStatic("createTime.desc");
        PageRequest pageRequest = new PageRequest(pageNo-1, pageSize, orders);
        Criteria<CtcOrder> specification = new Criteria<>();

        specification.add(Restrictions.eq("member", member, false));
        
        return ctcOrderDao.findAll(specification, pageRequest);
    }
    
    public List<CtcOrder> findAll(List<Predicate> predicateList) {
        List<CtcOrder> list;
        JPAQuery<CtcOrder> jpaQuery = queryFactory.selectFrom(ctcOrder);
        if (predicateList != null) {
            jpaQuery.where(predicateList.toArray(new Predicate[predicateList.size()]));
        }
        list = jpaQuery.orderBy(new OrderSpecifier<>(Order.DESC, ctcOrder.createTime)).fetch();
        return list;
    }
}

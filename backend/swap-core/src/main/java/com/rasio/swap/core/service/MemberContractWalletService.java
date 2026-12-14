package com.rasio.swap.core.service;

import com.rasio.swap.core.dao.ContractCoinRepository;
import com.rasio.swap.core.dao.MemberContractWalletDao;
import com.rasio.swap.core.entity.ContractCoin;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.shared.entity.Member;
import com.rasio.swap.core.entity.MemberContractWallet;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.MessageResult;
import com.querydsl.core.types.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@Slf4j
public class MemberContractWalletService extends BaseService {
    @Autowired
    private MemberContractWalletDao memberContractWalletDao;

    @Autowired
    private ContractCoinRepository contractCoinRepository;

    public MemberContractWallet findOne(Long id) {
        return memberContractWalletDao.findOne(id);
    }

    public MemberContractWallet findByMemberIdAndContractCoin(Long memberId, ContractCoin contractCoin) {
        return memberContractWalletDao.findByMemberIdAndContractCoin(memberId, contractCoin);
    }
    public Page<MemberContractWallet> findAll(Predicate predicate, Pageable pageable) {
        return memberContractWalletDao.findAll(predicate, pageable);
    }
    public MemberContractWallet save(MemberContractWallet memberContractWallet){
        return memberContractWalletDao.saveAndFlush(memberContractWallet);
    }

    public List<MemberContractWallet> findAllByMember(Member member) {
        return memberContractWalletDao.findAllByMemberId(member.getId());
    }

    public List<MemberContractWallet> findAllByMemberId(Long memberId) {
        return memberContractWalletDao.findAllByMemberId(memberId);
    }


    /**
     * Bekukan dompet (memengaruhi saldo)
     *
     * @param memberWallet
     * @param amount
     * @return
     */
    public MessageResult freezeUsdtBalance(MemberContractWallet memberWallet, BigDecimal amount) {
        int ret = memberContractWalletDao.freezeUsdtBalance(memberWallet.getId(), amount);
        if (ret > 0) {
            return MessageResult.success();
        } else {
            return MessageResult.error("Information Expired");
        }
    }

    /**
     * Cairkan dana yang dibekukan di dompet (memengaruhi saldo)
     *
     * @param memberWallet
     * @param amount
     * @return
     */
    public MessageResult thawUsdtBalance(MemberContractWallet memberWallet, BigDecimal amount) {
        int ret = memberContractWalletDao.thawUsdtBalance(memberWallet.getId(), amount);
        if (ret > 0) {
            return MessageResult.success();
        } else {
            return MessageResult.error("Information Expired");
        }
    }

    /**
     * Tambah saldo
     * @param walletId
     * @param amount
     */
    public void increaseUsdtBalance(Long walletId, BigDecimal amount){
        memberContractWalletDao.increaseUsdtBalance(walletId,amount);
    }

    /**
     * Kurangi saldo
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtBalance(Long walletId, BigDecimal amount) {
        memberContractWalletDao.decreaseUsdtBalance(walletId, amount);
    }

    /**
     * Tambah dana jaminan posisi long (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void increaseUsdtBuyPrincipalAmount(Long walletId, BigDecimal amount) {
        memberContractWalletDao.increaseUsdtBuyPrincipalAmount(walletId, amount);
    }

    /**
     * Tambah dana jaminan posisi long (memengaruhi saldo dibekukan)
     * @param walletId
     * @param amount
     */
    public void increaseUsdtBuyPrincipalAmountWithFrozen(Long walletId, BigDecimal amount) {
        memberContractWalletDao.increaseUsdtBuyPrincipalAmountWithFrozen(walletId, amount);
    }

    /**
     * Tambah dana jaminan posisi short (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void increaseUsdtSellPrincipalAmount(Long walletId, BigDecimal amount) {
        memberContractWalletDao.increaseUsdtSellPrincipalAmount(walletId, amount);
    }

    /**
     * Tambah dana jaminan posisi short (memengaruhi saldo dibekukan)
     * @param walletId
     * @param amount
     */
    public void increaseUsdtSellPrincipalAmountWithFrozen(Long walletId, BigDecimal amount) {
        memberContractWalletDao.increaseUsdtSellPrincipalAmountWithFrozen(walletId, amount);
    }

    /**
     * Kurangi dana jaminan posisi long (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtBuyPrincipalAmount(Long walletId, BigDecimal amount) {
        memberContractWalletDao.decreaseUsdtBuyPrincipalAmount(walletId, amount);
    }

    /**
     * Kurangi dana jaminan posisi long (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtBuyPrincipalAmountWithoutBalance(Long walletId, BigDecimal amount) {
        memberContractWalletDao.decreaseUsdtBuyPrincipalAmountWithoutBalance(walletId, amount);
    }

    /**
     * Kurangi dana jaminan posisi short (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtSellPrincipalAmount(Long walletId, BigDecimal amount) {
        memberContractWalletDao.decreaseUsdtSellPrincipalAmount(walletId, amount);
    }

    /**
     * Kurangi dana jaminan posisi short (memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtSellPrincipalAmountWithoutBalance(Long walletId, BigDecimal amount) {
        memberContractWalletDao.decreaseUsdtSellPrincipalAmountWithoutBalance(walletId, amount);
    }
    /**
     * Tambah aset yang dibekukan (tidak terkait dengan saldo)
     * @param id
     * @param amount
     */
    public void increaseUsdtFrozen(Long id, BigDecimal amount) {
        memberContractWalletDao.increaseUsdtFrozen(id, amount);
    }

    /**
     * Kurangi aset dibekukan (tidak memengaruhi saldo)
     * @param walletId
     * @param amount
     */
    public void decreaseUsdtFrozen(Long walletId, BigDecimal amount){
        memberContractWalletDao.decreaseUsdtFrozen(walletId,amount);
    }

    /**
     * Perbarui harga pembukaan dan ukuran posisi long
     * @param walletId
     * @param avaPrice
     * @param volume
     */
    public void updateUsdtBuyPriceAndPosition(Long walletId, BigDecimal avaPrice, BigDecimal volume) {
        memberContractWalletDao.updateUsdtBuyPriceAndPosition(walletId, avaPrice, volume);
    }

    /**
     * Perbarui harga pembukaan dan ukuran posisi short
     * @param walletId
     * @param avaPrice
     * @param volume
     */
    public void updateUsdtSellPriceAndPosition(Long walletId, BigDecimal avaPrice, BigDecimal volume) {
        memberContractWalletDao.updateUsdtSellPriceAndPosition(walletId, avaPrice, volume);
    }

    public void decreaseUsdtSellPositionAndPrincipalAmount(Long walletId, BigDecimal volume, BigDecimal principalAmount) {
        memberContractWalletDao.decreaseUsdtSellPositionAndPrincipalAmount(walletId, volume, principalAmount);
    }

    public void decreaseUsdtFrozenSellPositionAndPrincipalAmount(Long walletId, BigDecimal volume, BigDecimal principalAmount) {
        memberContractWalletDao.decreaseUsdtFrozenSellPositionAndPrincipalAmount(walletId, volume, principalAmount);
    }

    public void decreaseUsdtBuyPositionAndPrincipalAmount(Long walletId, BigDecimal volume, BigDecimal principalAmount) {
        memberContractWalletDao.decreaseUsdtBuyPositionAndPrincipalAmount(walletId, volume, principalAmount);
    }
    public void decreaseUsdtFrozenBuyPositionAndPrincipalAmount(Long walletId, BigDecimal volume, BigDecimal principalAmount) {
        memberContractWalletDao.decreaseUsdtFrozenBuyPositionAndPrincipalAmount(walletId, volume, principalAmount);
    }
    public int freezeUsdtSellPosition(Long walletId, BigDecimal volume) {
        return memberContractWalletDao.freezeUsdtSellPosition(walletId, volume);
    }
    public void thrawUsdtSellPosition(Long walletId, BigDecimal volume) {
        memberContractWalletDao.thrawUsdtSellPosition(walletId, volume);
    }
    public int freezeUsdtBuyPosition(Long walletId, BigDecimal volume) {
        return memberContractWalletDao.freezeUsdtBuyPosition(walletId, volume);
    }
    public void thrawUsdtBuyPosition(Long walletId, BigDecimal volume) {
        memberContractWalletDao.thrawUsdtBuyPosition(walletId, volume);
    }
    public void modifyUsdtBuyLeverage(Long walletId, BigDecimal leverage) {
        memberContractWalletDao.modifyUsdtBuyLeverage(walletId, leverage);
    }

    public void modifyUsdtSellLeverage(Long walletId, BigDecimal leverage) {
        memberContractWalletDao.modifyUsdtSellLeverage(walletId, leverage);
    }


    public List<MemberContractWallet> findAllNeedSync(ContractCoin contractCoin) {
        return memberContractWalletDao.findAllNeedSync(contractCoin.getId());
    }

    public void blastBuy(Long walletId) {
        memberContractWalletDao.blastBuy(walletId);
    }

    public void blastSell(Long walletId) {
        memberContractWalletDao.blastSell(walletId);
    }

    public void updateShareNumber(Long walletId, BigDecimal shareNumber) {
        memberContractWalletDao.updateShareNumber(walletId, shareNumber);
    }

    public void increaseUsdtProfit(Long walletId, BigDecimal pL) {
        memberContractWalletDao.increaseUsdtProfit(walletId, pL);
    }

    public void increaseUsdtLoss(Long walletId, BigDecimal pL) {
        memberContractWalletDao.increaseUsdtLoss(walletId, pL);
    }

    //Sesuaikan leverage kontrak
    public void modifyUsdtBuyAndSellLeverage(Long id, BigDecimal leverage) {
        memberContractWalletDao.updateUsdtBuyAndSellLeverage(id,leverage);
    }

    /* f5c position TP/SL (MemberContractWalletDao). 0 = none. */
    public int setTpsl(Long walletId, boolean isLong, BigDecimal tp, BigDecimal sl) {
        return isLong ? memberContractWalletDao.setUsdtBuyTpsl(walletId, tp, sl) : memberContractWalletDao.setUsdtSellTpsl(walletId, tp, sl);
    }

    public int attachTpsl(Long walletId, boolean isLong, BigDecimal tp, BigDecimal sl) {
        return isLong ? memberContractWalletDao.attachUsdtBuyTpsl(walletId, tp, sl) : memberContractWalletDao.attachUsdtSellTpsl(walletId, tp, sl);
    }

    public int claimTpsl(Long walletId, boolean isLong, BigDecimal volume, BigDecimal level) {
        return isLong ? memberContractWalletDao.claimUsdtBuyTpsl(walletId, volume, level) : memberContractWalletDao.claimUsdtSellTpsl(walletId, volume, level);
    }

    public int clearTpslIfFlat(Long walletId) {
        return memberContractWalletDao.clearTpslIfFlat(walletId);
    }
}

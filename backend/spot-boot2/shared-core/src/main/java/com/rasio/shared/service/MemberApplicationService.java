package com.rasio.shared.service;

import com.rasio.shared.constant.AuditStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.PromotionLevel;
import com.rasio.shared.constant.PromotionRewardType;
import com.rasio.shared.constant.RewardRecordType;
import com.rasio.shared.constant.TransactionType;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberApplication;
import com.rasio.shared.entity.MemberPromotion;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.entity.MemberWallet;
import com.rasio.shared.entity.RewardPromotionSetting;
import com.rasio.shared.entity.RewardRecord;

import com.alibaba.fastjson.JSONObject;

import com.rasio.shared.dao.MemberApplicationDao;
import com.rasio.shared.dao.MemberDao;

import com.rasio.shared.es.ESUtils;
import com.rasio.shared.pagination.PageResult;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.util.BigDecimalUtils;
import com.rasio.shared.vendor.provider.SMSProvider;
import com.querydsl.core.types.Predicate;
import com.querydsl.jpa.impl.JPAQuery;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.rasio.shared.constant.AuditStatus.AUDIT_DEFEATED;
import static com.rasio.shared.constant.AuditStatus.AUDIT_SUCCESS;
import static com.rasio.shared.constant.RealNameStatus.NOT_CERTIFIED;
import static com.rasio.shared.constant.RealNameStatus.VERIFIED;
import static com.rasio.shared.entity.QMemberApplication.memberApplication;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Layanan formulir pemeriksaan anggota
 * @date 2019/12/26 15:10
 */
@Service
@Slf4j
public class MemberApplicationService extends BaseService {

    @Autowired
    private MemberApplicationDao memberApplicationDao;

    @Value("${commission.need.real-name:1}")
    private int needRealName ;
    
    @Value("${commission.promotion.second-level:0}")
    private int promotionSecondLevel ;

    @Autowired
    private MemberDao memberDao;

    @Autowired
    private MemberWalletService memberWalletService ;

    @Autowired
    private RewardRecordService rewardRecordService ;

    @Autowired
    private RewardPromotionSettingService rewardPromotionSettingService ;

    @Autowired
    private MemberTransactionService memberTransactionService ;

    @Autowired
    private MemberPromotionService memberPromotionService ;
    
	@Autowired
    private SMSProvider smsProvider;

    @Autowired
    private ESUtils esUtils;


    @Override
    public List<MemberApplication> findAll() {
        return memberApplicationDao.findAll();
    }

    public Page<MemberApplication> findAll(Predicate predicate, Pageable pageable) {
        return memberApplicationDao.findAll(predicate, pageable);
    }

    public MemberApplication findOne(Long id) {
        return memberApplicationDao.findById(id).orElse(null);
    }

    public MemberApplication save(MemberApplication memberApplication) {
        return memberApplicationDao.save(memberApplication);
    }

    public List<MemberApplication> findLatelyReject(Member member) {
        return memberApplicationDao.findMemberApplicationByMemberAndAuditStatusOrderByIdDesc(member, AuditStatus.AUDIT_DEFEATED);
    }

    /**
     * Objek kriteria kueri; paginasi diterapkan jika pageNo dan pageSize sama-sama disertakan
     *
     * @param predicateList
     * @param pageNo
     * @param pageSize
     * @return
     */
    @Transactional(readOnly = true)
    public PageResult<MemberApplication> query(List<Predicate> predicateList, Integer pageNo, Integer pageSize) {
        List<MemberApplication> list;
        JPAQuery<MemberApplication> jpaQuery = queryFactory.selectFrom(memberApplication);
        if (predicateList != null) {
            jpaQuery.where(predicateList.toArray(new Predicate[predicateList.size()]));
        }
        jpaQuery.orderBy(memberApplication.createTime.desc());
        if (pageNo != null && pageSize != null) {
            list = jpaQuery.offset((pageNo - 1) * pageSize).limit(pageSize).fetch();
        } else {
            list = jpaQuery.fetch();
        }
        return new PageResult<>(list, jpaQuery.fetchCount());
    }

    /**
     * Lolos pemeriksaan
     *
     * @param application
     */
    @Transactional(rollbackFor = Exception.class)
    public void auditPass(MemberApplication application) {
        Member member = application.getMember();
        member.setMemberLevel(MemberLevelEnum.REALNAME);// Anggota dengan identitas terverifikasi
        member.setRealName(application.getRealName());// Tambahkan nama asli anggota
        member.setIdNumber(application.getIdCard());// Nomor kartu identitas anggota
        member.setRealNameStatus(VERIFIED);// Ubah status anggota menjadi terverifikasi
        member.setApplicationTime(new Date());
        memberDao.save(member);
        application.setAuditStatus(AUDIT_SUCCESS);//Pemeriksaan berhasil
        // Berikan bonus setelah lolos pemeriksaan
        if(needRealName==1){
            if(member.getInviterId() != null) {
                Member member1 = memberDao.findById(member.getInviterId()).orElse(null);
                promotion(member1, member);
            }
        }
        // Bonus verifikasi identitas
        // Bonus untuk anggota yang diundang itu sendiri
        RewardPromotionSetting rewardPromotionSetting = rewardPromotionSettingService.findByType(PromotionRewardType.REGISTER);
        if (rewardPromotionSetting != null) {
        	BigDecimal amount1 = JSONObject.parseObject(rewardPromotionSetting.getInfo()).getBigDecimal("one");
			MemberWallet memberWallet = memberWalletService.findByCoinAndMember(rewardPromotionSetting.getCoin(), member);
			memberWallet.setBalance(BigDecimalUtils.add(memberWallet.getBalance(), amount1));
	        memberWalletService.save(memberWallet);
	        RewardRecord rewardRecord = new RewardRecord();
	        rewardRecord.setAmount(amount1);
	        rewardRecord.setCoin(rewardPromotionSetting.getCoin());
	        rewardRecord.setMember(member);
	        rewardRecord.setRemark(rewardPromotionSetting.getType().getCnName());
	        rewardRecord.setType(RewardRecordType.PROMOTION);
	        rewardRecordService.save(rewardRecord);
	        MemberTransaction memberTransactionMember = new MemberTransaction();
	        memberTransactionMember.setFee(BigDecimal.ZERO);
	        memberTransactionMember.setAmount(amount1);
	        memberTransactionMember.setSymbol(rewardPromotionSetting.getCoin().getUnit());
	        memberTransactionMember.setType(TransactionType.PROMOTION_AWARD);
	        memberTransactionMember.setMemberId(member.getId());
	        memberTransactionMember.setRealFee("0");
	        memberTransactionMember.setDiscountFee("0");
	        memberTransactionMember.setCreateTime(new Date());
	        memberTransactionService.save(memberTransactionMember);
	        
	        // Kirim notifikasi
			try {
				//smsProvider.sendCustomMessage(member.getMobilePhone(), "Selamat! Bonus pendaftaran dan verifikasi identitas Anda sebesar " + amount1.setScale(2, BigDecimal.ROUND_HALF_DOWN) + " BZB sudah masuk ke saldo Anda. Undang teman untuk mendapatkan lebih banyak bonus!" );
			} catch (Exception e) {
				e.printStackTrace();
			}
        }
        memberApplicationDao.save(application);
    }
    
    
    /**
     * Bonus promosi
     * @param member1  Pengundang (bonus tingkat 1)
     * @param member   Pengguna yang diundang
     */
    private void promotion(Member member1, Member member) {
    	
        RewardPromotionSetting rewardPromotionSetting = rewardPromotionSettingService.findByType(PromotionRewardType.REGISTER);
        if (rewardPromotionSetting != null) {
            MemberWallet memberWallet1 = memberWalletService.findByCoinAndMember(rewardPromotionSetting.getCoin(), member1);

            BigDecimal amount1 = JSONObject.parseObject(rewardPromotionSetting.getInfo()).getBigDecimal("one");
            memberWallet1.setBalance(BigDecimalUtils.add(memberWallet1.getBalance(), amount1));
            memberWalletService.save(memberWallet1);
            RewardRecord rewardRecord1 = new RewardRecord();
            rewardRecord1.setAmount(amount1);
            rewardRecord1.setCoin(rewardPromotionSetting.getCoin());
            rewardRecord1.setMember(member1);
            rewardRecord1.setRemark(rewardPromotionSetting.getType().getCnName());
            rewardRecord1.setType(RewardRecordType.PROMOTION);
            rewardRecordService.save(rewardRecord1);
            MemberTransaction memberTransaction = new MemberTransaction();
            memberTransaction.setFee(BigDecimal.ZERO);
            memberTransaction.setAmount(amount1);
            memberTransaction.setSymbol(rewardPromotionSetting.getCoin().getUnit());
            memberTransaction.setType(TransactionType.PROMOTION_AWARD);
            memberTransaction.setMemberId(member1.getId());
            memberTransaction.setRealFee("0");
            memberTransaction.setDiscountFee("0");
            memberTransaction.setCreateTime(new Date());
            memberTransactionService.save(memberTransaction);
            
            // Kirim notifikasi
    		try {
				//smsProvider.sendCustomMessage(member1.getMobilePhone(), "Selamat! Pengguna dengan nomor " + member.getMobilePhone().substring(0,3) + "****" + member.getMobilePhone().substring(member.getMobilePhone().length() - 4, member.getMobilePhone().length()) + " yang Anda undang telah menyelesaikan verifikasi. Bonus rujukan tingkat 1 sebesar " + amount1.setScale(2, BigDecimal.ROUND_HALF_DOWN) + " BZB sudah masuk ke saldo Anda!" );
			} catch (Exception e) {
				e.printStackTrace();
			}
        }
        
        member1.setFirstLevel(member1.getFirstLevel() + 1);

        MemberPromotion one = new MemberPromotion();
        one.setInviterId(member1.getId());
        one.setInviteesId(member.getId());
        one.setLevel(PromotionLevel.ONE);
        memberPromotionService.save(one);
        // Jika pengaturan bonus tingkat 2 diaktifkan
        if(promotionSecondLevel == 1) {
	        if (member1.getInviterId() != null) {
	            Member member2 = memberDao.findById(member1.getInviterId()).orElse(null);
	            // Jika A merekomendasikan B, lalu B merekomendasikan C, A dan B sama-sama dapat hadiah ketika C lolos verifikasi identitas.
	            promotionLevelTwo(rewardPromotionSetting, member2, member);
	        }
        }
    }

    private void promotionLevelTwo(RewardPromotionSetting rewardPromotionSetting, Member member2, Member member) {
        if (rewardPromotionSetting != null) {
            MemberWallet memberWallet2 = memberWalletService.findByCoinAndMember(rewardPromotionSetting.getCoin(), member2);
            BigDecimal amount2 = JSONObject.parseObject(rewardPromotionSetting.getInfo()).getBigDecimal("two");
            memberWallet2.setBalance(BigDecimalUtils.add(memberWallet2.getBalance(), amount2));
            memberWalletService.save(memberWallet2);
            RewardRecord rewardRecord2 = new RewardRecord();
            rewardRecord2.setAmount(amount2);
            rewardRecord2.setCoin(rewardPromotionSetting.getCoin());
            rewardRecord2.setMember(member2);
            rewardRecord2.setRemark(rewardPromotionSetting.getType().getCnName());
            rewardRecord2.setType(RewardRecordType.PROMOTION);
            rewardRecordService.save(rewardRecord2);
            MemberTransaction memberTransaction = new MemberTransaction();
            memberTransaction.setFee(BigDecimal.ZERO);
            memberTransaction.setAmount(amount2);
            memberTransaction.setSymbol(rewardPromotionSetting.getCoin().getUnit());
            memberTransaction.setType(TransactionType.PROMOTION_AWARD);
            memberTransaction.setMemberId(member2.getId());
            memberTransaction.setRealFee("0");
            memberTransaction.setDiscountFee("0");
            memberTransaction.setCreateTime(new Date());
            memberTransactionService.save(memberTransaction);
            
            // Kirim notifikasi
    		try {
				//smsProvider.sendCustomMessage(member2.getMobilePhone(), "Selamat! Pengguna dengan nomor " + member.getMobilePhone().substring(0,3) + "****" + member.getMobilePhone().substring(member.getMobilePhone().length() - 4, member.getMobilePhone().length()) + " yang Anda undang telah menyelesaikan verifikasi. Bonus rujukan tingkat 2 sebesar " + amount2.setScale(2, BigDecimal.ROUND_HALF_DOWN) + " BZB sudah masuk ke saldo Anda!" );
			} catch (Exception e) {
				e.printStackTrace();
			}
        }
        member2.setSecondLevel(member2.getSecondLevel() + 1);
        MemberPromotion two = new MemberPromotion();
        two.setInviterId(member2.getId());
        two.setInviteesId(member.getId());
        two.setLevel(PromotionLevel.TWO);
        memberPromotionService.save(two);
        if (member2.getInviterId() != null) {
            Member member3 = memberDao.findById(member2.getInviterId()).orElse(null);
            member3.setThirdLevel(member3.getThirdLevel() + 1);
        }
    }

    public long countAuditing(){
        return memberApplicationDao.countAllByAuditStatus(AuditStatus.AUDIT_ING);
    }

    /**
     * Tidak lolos pemeriksaan
     *
     * @param application
     */
    @Transactional
    public void auditNotPass(MemberApplication application) {
        Member member = application.getMember();
        member.setRealNameStatus(NOT_CERTIFIED);//Status verifikasi identitas anggota: belum terverifikasi
        member.setMemberLevel(MemberLevelEnum.GENERAL);//Anggota dengan identitas terverifikasi
        member.setRealName(null);//Atur ulang nama anggota
        member.setIdNumber(null);//Atur ulang nomor kartu identitas anggota
        member.setApplicationTime(null);//Atur ulang waktu verifikasi identitas anggota
        memberDao.save(member);
        application.setAuditStatus(AUDIT_DEFEATED);//Pemeriksaan gagal
        memberApplicationDao.save(application);
    }

    /**
     * Pencarian berdasarkan nomor kartu identitas menghasilkan beberapa entri
     * @param idCard
     * @return
     */
    public int queryByIdCard(String idCard) {
        return memberApplicationDao.queryByIdCard(idCard);
    }
}

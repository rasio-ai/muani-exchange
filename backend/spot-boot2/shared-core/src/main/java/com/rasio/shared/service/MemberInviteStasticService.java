package com.rasio.shared.service;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.ActivityDao;
import com.rasio.shared.dao.MemberInviteStasticDao;
import com.rasio.shared.dao.MemberInviteStasticRankDao;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberInviteStastic;
import com.rasio.shared.entity.MemberInviteStasticRank;
import com.rasio.shared.entity.MemberTransaction;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.vo.InviteManagementVO;
import com.rasio.shared.vo.MemberInviteStasticVO;

@Service
public class MemberInviteStasticService extends BaseService {
	
		@Autowired
	    private MemberInviteStasticDao memberInviteStasticDao;
		
		@Autowired
		private MemberInviteStasticRankDao memberInviteStasticRankDao;

		public MemberInviteStastic findByMemberId(Long id) {
			return memberInviteStasticDao.findByMemberId(id);
		}
		
		public MemberInviteStastic findById(Long id) {
			return memberInviteStasticDao.findOneById(id);
		}
		
		public MemberInviteStasticRank findByRankId(Long id) {
			return memberInviteStasticRankDao.findOneById(id);
		}
		
		/**
		 * Ambil N teratas berdasarkan total komisi yang dibagikan
		 * @return
		 */
		public List<MemberInviteStastic> topRewardAmount(int count){
			return memberInviteStasticDao.getTopTotalAmount(count);
		}
		
		public MemberInviteStastic save(MemberInviteStastic memberInviteStastic) {
	        return memberInviteStasticDao.save(memberInviteStastic);
	    }
		
		public MemberInviteStasticRank saveRank(MemberInviteStasticRank memberInviteStasticRank) {
			return memberInviteStasticRankDao.save(memberInviteStasticRank);
		}
		
		/**
		 * Ambil N teratas berdasarkan jumlah orang yang diundang
		 * @param count
		 * @return
		 */
		public List<MemberInviteStastic> topInviteCount(int count) {
			return memberInviteStasticDao.getTopInviteCount(count);
		}
		
		/**
		 * Ambil peringkat harian, mingguan, atau bulanan sesuai jenis (catatan: data berasal dari tabel yang berbeda)
		 * @param type(0: harian, 1: mingguan, 2: bulanan)
		 * @param count
		 * @return
		 */
		public List<MemberInviteStasticRank> topInviteCountByType(int type, int count) {
			return memberInviteStasticRankDao.getLastedRankByType(type, count);
		}
		
		/**
		 * Daftar peringkat (untuk panel administrasi)
		 * @param imVO
		 * @return
		 */
	    public Page<MemberInviteStastic> queryCondition(MemberInviteStasticVO imVO) {
	        Criteria<MemberInviteStastic> criteria = new Criteria<>();
	        Sort sort = null;
	        if(imVO.getRankType().intValue() == 0) {
	        	sort = criteria.sort("levelOne.desc");
	        }
	        if(imVO.getRankType().intValue() == 1) {
	        	sort = criteria.sort("estimatedReward.desc");
	        }
	        
	        if(StringUtils.isNotEmpty(imVO.getMobilePhone())){
	            criteria.add(Restrictions.eq("userIdentify", imVO.getMobilePhone(), false));
	        }
	        
	        PageRequest pageRequest = PageRequest.of(imVO.getPageNo() - 1, imVO.getPageSize(), sort);
	        return memberInviteStasticDao.findAll(criteria,pageRequest);
	    }
}

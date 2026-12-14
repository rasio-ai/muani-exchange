package com.rasio.shared.service;

import com.rasio.shared.dao.MemberWeightUpperDao;
import com.rasio.shared.entity.Member;
import com.rasio.shared.entity.MemberWeightUpper;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.Visitor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * @author sulinxin
 */
@Service
public class MemberWeightUpperService extends BaseService {

    @Autowired
    private MemberWeightUpperDao memberWeightUpperDao;
    @Autowired
    private MemberService memberService;

    public MemberWeightUpper findMemberWeightUpperByMemberId(Long memberId) {
        Criteria<MemberWeightUpper> specification = new Criteria<MemberWeightUpper>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        return memberWeightUpperDao.findOne(specification).orElse(null);
    }

    public List<MemberWeightUpper> findAllByUpperIds(String uppers) {
        String[] idss = uppers.split(",");
        List<Long> ids = new ArrayList<>();
        for(String id:idss){
            ids.add(Long.parseLong(id));
        }
        return memberWeightUpperDao.findAllByUpperIds(ids);
    }

    public MemberWeightUpper saveMemberWeightUpper(Member member) {
        MemberWeightUpper memberWeightUpper = this.findMemberWeightUpperByMemberId(member.getId());
        if(memberWeightUpper!=null){
            return memberWeightUpper;
        }
        memberWeightUpper = new MemberWeightUpper();
        //Cari anggota di tingkat atas jika ada
        if(member.getInviterId()!=null){
            Member inviter = memberService.findOne(member.getInviterId());
            //Ada anggota di tingkat atas
            MemberWeightUpper upper = this.saveMemberWeightUpper(inviter);
            memberWeightUpper.setFirstMemberId(upper.getFirstMemberId());
            memberWeightUpper.setRate(0);
            memberWeightUpper.setMemberId(member.getId());
            String uppers = upper.getUpper();
            if(uppers==null || "".equals(uppers.trim())){
                uppers = upper.getMemberId().toString();
            }else {
                uppers = uppers+","+upper.getMemberId();
            }
            memberWeightUpper.setUpper(uppers);
        }else {
            //Tingkat tertinggi
            if("1".equals(member.getSuperPartner())){
                memberWeightUpper.setRate(100);
            }else {
                memberWeightUpper.setRate(0);
            }
            memberWeightUpper.setFirstMemberId(member.getId());
            memberWeightUpper.setMemberId(member.getId());
            memberWeightUpper.setUpper(null);

        }
        memberWeightUpper = memberWeightUpperDao.save(memberWeightUpper);
        return memberWeightUpper;
    }
}

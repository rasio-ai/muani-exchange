package com.rasio.shared.service;

import com.rasio.shared.dao.MemberDao;
import com.rasio.shared.entity.Member;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.rasio.shared.vo.InviteManagementVO;
import com.google.common.collect.Lists;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestBody;

import java.text.SimpleDateFormat;
import java.util.*;

@Slf4j
@Service
public class InviteManagementService extends BaseService{
    @Autowired
    private MemberDao dao;

    /**
     * Secara bawaan, kueri mencakup semua pengguna
     * @return
     */
    public Page<Member> lookAll(@RequestBody InviteManagementVO inviteManagementVO) {
        Criteria<Member> releaseBalance = new Criteria<>();
        Sort sort = releaseBalance.sort("registrationTime.desc");
        // PageNum: halaman saat ini; PageSize: jumlah entri per halaman
        PageRequest pageRequest = PageRequest.of(inviteManagementVO.getPageNo() - 1,inviteManagementVO.getPageSize(),sort);
        return dao.findAll(releaseBalance,pageRequest);
    }

    /**
     * Cari berdasarkan kriteria
     * @param imVO
     * @return
     */
    public Page<Member> queryCondition(InviteManagementVO imVO) {
        Criteria<Member> criteria = new Criteria<>();
        Sort sort = criteria.sort("registrationTime.desc");
        if(StringUtils.isNotEmpty(imVO.getRealName())){
            criteria.add(Restrictions.eq("realName", imVO.getRealName(), false));
        }
        if(StringUtils.isNotEmpty(imVO.getMobilePhone())){
            criteria.add(Restrictions.eq("mobilePhone", imVO.getMobilePhone(), false));
        }
        if(StringUtils.isNotEmpty(imVO.getEmail())){
            criteria.add(Restrictions.eq("email", imVO.getEmail(), false));
        }
        PageRequest pageRequest = PageRequest.of(imVO.getPageNo() - 1,imVO.getPageSize(),sort);
        return dao.findAll(criteria,pageRequest);
    }

    /**
     * Cari pengguna tingkat 1 dan 2 berdasarkan id
     * @param inviteManagementVO
     * @return
     */
    public Page<Member> queryId(InviteManagementVO inviteManagementVO) {
        Member member = dao.findById(inviteManagementVO.getId()).orElse(null);
        // Ambil id pengguna saat ini, lalu cari semua data dengan ID pengundang yang sama dengan id tersebut
        List<Member> memberList = new ArrayList<>();
        List<Member> firstMemberList = dao.findAllByInviterId(member.getId());
        for (int i = 0; i < firstMemberList.size(); i++) {
            memberList.add(firstMemberList.get(i));
        }
        // Simpan data tingkat pertama.
        Set set = new HashSet();
        for (int i = 0; i < firstMemberList.size(); i++) {
            set.add(firstMemberList.get(i).getId());
        }
        for (Object setId : set) {
            List<Member> list = dao.findAllByInviterId((Long) setId);
            for (int i = 0; i < list.size(); i++) {
                memberList.add(list.get(i));
            }
        }
        // Urutkan list hasil kueri berdasarkan ID secara menurun
        ListSort(memberList);
        Pageable pageable = PageRequest.of(inviteManagementVO.getPageNumber() -1, inviteManagementVO.getPageSize());
        PageImpl<Member> pageData = getPageData(pageable, memberList);

        return pageData;
    }

    /**
     * Utilitas paginasi list
     * @param pageable
     * @param maps
     * @return
     */
    private PageImpl<Member> getPageData(Pageable pageable, List<Member> maps) {
        PageImpl<Member> page = null;
        try {
            // Awal setiap halaman
            int startValue = pageable.getPageNumber() * pageable.getPageSize();
            // Akhir setiap halaman
            int endValue = (pageable.getPageNumber() + 1) * pageable.getPageSize();
            if (endValue > maps.size()) {
                endValue = maps.size();
            }
            List<Member> dataList = Lists.newArrayList();
            for (int i = startValue; i <endValue ; i++) {
                dataList.add(maps.get(i));
            }
            Long count = 0L;
            if(dataList != null && dataList.size()>0){
                count = Long.valueOf(maps.size());
            }
            page = new PageImpl<>(dataList,pageable,count);
        } catch (Exception e) {
            log.info("Gagal mengambil data per halaman getPageData={}",e);
        }
        return page;
    }

    /**
     * Urutkan koleksi list
     * @param list
     */
    private static void ListSort(List<Member> list) {
        Collections.sort(list, (o1, o2) -> {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            try {
                Date dt1 = format.parse(String.valueOf(o1.getRegistrationTime()));
                Date dt2 = format.parse(String.valueOf(o2.getRegistrationTime()));
                if (dt1.getTime() < dt2.getTime()) {
                    return 1;
                } else if (dt1.getTime() > dt2.getTime()) {
                    return -1;
                } else {
                    return 0;
                }
            } catch (Exception e) {
                log.info("Gagal mengurutkan waktu dari terbaru ListSort={}",e);
            }
            return 0;
        });
    }
}

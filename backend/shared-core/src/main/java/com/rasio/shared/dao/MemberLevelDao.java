package com.rasio.shared.dao;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.MemberLevel;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Dao tingkat keanggotaan
 * @date 2019/12/26 17:24
 */
public interface MemberLevelDao extends BaseDao<MemberLevel> {

    MemberLevel findOneByIsDefault(Boolean isDefault);

    @Query("update MemberLevel set isDefault = false  where isDefault = true ")
    @Modifying
    int updateDefault();
}

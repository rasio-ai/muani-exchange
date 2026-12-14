package com.rasio.shared.dao;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.Announcement;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/3/5 15:32
 */
public interface AnnouncementDao extends BaseDao<Announcement> {

    @Query("select max(s.sort) from Announcement s")
    int findMaxSort();


    /**
     * Ambil pengumuman sebelumnya
     * @param annId
     * @return
     */
    @Query(value = "select * from announcement where id<:annId AND is_show=1 AND lang=:lang ORDER by id desc limit 0,1",nativeQuery = true)
    Announcement getBack(@Param("annId") long annId, @Param("lang") String lang);

    /**
     * Ambil pengumuman berikutnya
     * @param annId
     * @return
     */
    @Query(value = "select * from announcement where id>:annId AND is_show=1 AND lang=:lang limit 0,1",nativeQuery = true)
    Announcement getNext(@Param("annId") long annId, @Param("lang") String lang);
}

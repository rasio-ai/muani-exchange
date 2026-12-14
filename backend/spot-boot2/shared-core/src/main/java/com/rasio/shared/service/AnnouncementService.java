package com.rasio.shared.service;

import com.rasio.shared.dao.AnnouncementDao;
import com.rasio.shared.entity.Announcement;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.List;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/3/5 15:24
 */
@Service
public class AnnouncementService extends BaseService<Announcement> {
    @Autowired
    private AnnouncementDao announcementDao;

    public Announcement save(Announcement announcement) {
        return announcementDao.save(announcement);
    }

    @Override
    public List<Announcement> findAll() {
        return announcementDao.findAll();
    }

    public Announcement findById(Long id) {
        return announcementDao.findById(id).orElse(null);
    }

    public void deleteById(Long id) {
        announcementDao.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteBatch(Long[] ids) {
        for (Long id : ids) {
            Announcement announcement = findById(id);
            Assert.notNull(announcement, "validate id!");
            deleteById(id);
        }
    }

    public int getMaxSort(){
        return announcementDao.findMaxSort();
    }

    public Page<Announcement> findAll(Predicate predicate, Pageable pageable) {
        return announcementDao.findAll(predicate, pageable);
    }


    /**
     * Ambil pengumuman sebelumnya
     * @param id
     * @return
     */
    public Announcement getBack(long id, String lang){
    	Announcement back = announcementDao.getBack(id, lang);
    	// Konten tidak perlu dikirim
    	if(back != null) {
    		back.setContent(null);
    	}
        return back;
    }

    /**
     * Ambil pengumuman berikutnya
     * @param id
     * @return
     */
    public Announcement getNext(long id, String lang){
    	Announcement next = announcementDao.getNext(id, lang);
    	if(next != null) {
    		next.setContent(null);
    	}
        return next;
    }
}

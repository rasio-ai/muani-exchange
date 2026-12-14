package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.ActivityDao;
import com.rasio.shared.entity.Activity;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;

import java.util.List;

@Service
public class ActivityService extends BaseService {
	
	@Autowired
    private ActivityDao activityDao;
	
	public Activity findOne(Long id) {
		return activityDao.findById(id).orElse(null);
	}
	
    public Activity save(Activity activity) {
        return activityDao.save(activity);
    }

    public Activity saveAndFlush(Activity activity) {
        return activityDao.saveAndFlush(activity);
    }
    
    public Activity findById(Long id) {
        return activityDao.findById(id).orElse(null);
    }
    
    public Page<Activity> findAll(Predicate predicate, Pageable pageable){
    	return activityDao.findAll(predicate, pageable);
    }

	public Page<Activity> queryByStep(int pageNo, int pageSize, int step) {
        Sort orders = Criteria.sortStatic("createTime.desc");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo - 1, pageSize, orders);
        //Kriteria kueri
        Criteria<Activity> specification = new Criteria<Activity>();
        if(step != -1) {
        	specification.add(Restrictions.eq("step", step, false));
        }
        specification.add(Restrictions.eq("status", 1, false));
        return activityDao.findAll(specification, pageRequest);
	}

	public List<Activity> findByTypeAndStep(int type, int step) {
	    return activityDao.findAllByTypeAndStep(type, step);
    }
}

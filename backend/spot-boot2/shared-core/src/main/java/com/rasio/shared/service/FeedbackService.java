package com.rasio.shared.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.shared.dao.FeedbackDao;
import com.rasio.shared.entity.Feedback;
import com.rasio.shared.service.Base.BaseService;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 19 Maret 2020
 */
@Service
public class FeedbackService extends BaseService {
    @Autowired
    private FeedbackDao feedbackDao;

    public Feedback save(Feedback feedback){
        return feedbackDao.save(feedback);
    }
}

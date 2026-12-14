package com.rasio.shared.dao;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.rasio.shared.entity.MemberLog;


public interface MemberLogDao extends MongoRepository<MemberLog,Long> {
}

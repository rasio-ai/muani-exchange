package com.rasio.exchange.core.dao;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.rasio.exchange.core.entity.ExchangeOrderDetail;
import com.rasio.exchange.core.entity.ExchangeTrade;

public interface ExchangeTradeRepository extends MongoRepository<ExchangeTrade,String> {
}

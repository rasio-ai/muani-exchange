package com.rasio.market.dao;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.rasio.exchange.core.entity.ExchangeTrade;

public interface TradeRepository extends MongoRepository<ExchangeTrade,Long>{
}

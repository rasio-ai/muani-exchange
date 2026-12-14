package com.rasio.exchange.core.dao;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rasio.exchange.core.entity.FavorSymbol;

import java.util.List;

public interface FavorSymbolRepository extends JpaRepository<FavorSymbol,Long>{
    FavorSymbol findByMemberIdAndSymbol(Long memberId,String symbol);
    List<FavorSymbol> findAllByMemberId(Long memberId);
}

package com.rasio.exchange.core.service;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.rasio.exchange.core.dao.FavorSymbolRepository;
import com.rasio.exchange.core.entity.FavorSymbol;
import com.rasio.shared.util.DateUtil;

import java.util.List;

@Service
public class FavorSymbolService {
    @Autowired
    private FavorSymbolRepository favorSymbolRepository;

    /**
     * Tambahkan favorit
     * @param memberId
     * @param symbol
     * @return
     */
    public FavorSymbol add(Long memberId,String symbol){
        FavorSymbol favor = new FavorSymbol();
        favor.setMemberId(memberId);
        favor.setAddTime(DateUtil.getDateTime());
        favor.setSymbol(symbol);
        return favorSymbolRepository.save(favor);
    }

    /**
     * Hapus favorit
     * @param memberId
     * @param symbol
     */
    public void delete(Long memberId,String symbol){
        FavorSymbol favor = favorSymbolRepository.findByMemberIdAndSymbol(memberId,symbol);
        if(favor != null){
            favorSymbolRepository.delete(favor);
        }
    }

    /**
     * Cari semua favorit anggota
     * @param memberId
     * @return
     */
    public List<FavorSymbol> findByMemberId(Long memberId){
        return favorSymbolRepository.findAllByMemberId(memberId);
    }

    /**
     * Cari satu favorit
     * @param memberId
     * @param symbol
     * @return
     */
    public FavorSymbol findByMemberIdAndSymbol(Long memberId,String symbol){
        return favorSymbolRepository.findByMemberIdAndSymbol(memberId,symbol);
    }
}

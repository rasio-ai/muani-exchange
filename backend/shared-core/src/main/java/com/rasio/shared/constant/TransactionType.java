package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public enum TransactionType implements BaseEnum {
    RECHARGE("Setoran"),
    WITHDRAW("Penarikan"),
    TRANSFER_ACCOUNTS("Transfer"),
    EXCHANGE("Perdagangan antarkripto"),
    OTC_BUY("Pembelian dengan fiat"),
    OTC_SELL("Penjualan dengan fiat"),
    ACTIVITY_AWARD("Bonus kegiatan"),
    PROMOTION_AWARD("Bonus rujukan"),
    DIVIDEND("Dividen"),
    VOTE("Pemungutan suara"),
    ADMIN_RECHARGE("Setoran manual"),
    MATCH("Pencocokan"),
    ACTIVITY_BUY("Penukaran dalam program"),
    CTC_BUY("Pembelian CTC"),
    CTC_SELL("Penjualan CTC"),
    RED_OUT("Pengiriman angpau"),
    RED_IN("Penerimaan angpau"),
    WITHDRAWCODE_OUT("Penarikan dengan kode penarikan"),
    WITHDRAWCODE_IN("Setoran dengan kode penarikan"),
    CONTRACT_FEE("Biaya kontrak perpetual"),
    CONTRACT_PROFIT("Laba kontrak perpetual"),
    CONTRACT_LOSS("Rugi kontrak perpetual"),
    OPTION_FAIL("Kontrak opsi gagal"),
    OPTION_FEE("Biaya kontrak opsi"),
    OPTION_REWARD("Hadiah kontrak opsi"),
    CONTRACT_AWARD("Rabat kontrak"),
    LEVEL_AWARD("Bonus tingkat setara"),
    PLATFORM_FEE_AWARD("Pendapatan platform dari biaya transaksi"),
    SECOND_FAIL("Kontrak detik gagal"),
    SECOND_REWARD("Hadiah kontrak detik"),
    FINANCE_REWARD("Bunga investasi"),
    SWAP("Bunga semalam"); // swaphours: CFD daily swap (overnight financing), ordinal 31; append only, ordinals are stored

    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return this.ordinal();
    }

    public static TransactionType valueOfOrdinal(int ordinal){
        switch (ordinal){
            case 0:return RECHARGE;
            case 1:return WITHDRAW;
            case 2:return TRANSFER_ACCOUNTS;
            case 3:return EXCHANGE;
            case 4:return OTC_BUY;
            case 5:return OTC_SELL;
            case 6:return ACTIVITY_AWARD;
            case 7:return PROMOTION_AWARD;
            case 8:return DIVIDEND;
            case 9:return VOTE;
            case 10:return ADMIN_RECHARGE;
            case 11:return MATCH;
            case 12:return ACTIVITY_BUY;
            case 13:return CTC_BUY;
            case 14:return CTC_SELL;
            case 15:return RED_OUT;
            case 16:return RED_IN;
            case 17:return WITHDRAWCODE_OUT;
            case 18:return WITHDRAWCODE_IN;
            case 19:return CONTRACT_FEE;
            case 20:return CONTRACT_PROFIT;
            case 21:return CONTRACT_LOSS;
            case 22:return OPTION_FAIL;
            case 23:return OPTION_FEE;
            case 24:return OPTION_REWARD;
            case 25:return CONTRACT_AWARD;
            case 26:return LEVEL_AWARD;
            case 27:return PLATFORM_FEE_AWARD;
            case 28:return SECOND_FAIL;
            case 29:return SECOND_REWARD;
            case 30:return FINANCE_REWARD;
            case 31:return SWAP;
            default:return null;
        }
    }
    public static int parseOrdinal(TransactionType ordinal) {
        if (TransactionType.RECHARGE.equals(ordinal)) {
            return 0;
        } else if (TransactionType.WITHDRAW.equals(ordinal)) {
            return 1;
        } else if (TransactionType.TRANSFER_ACCOUNTS.equals(ordinal)) {
            return 2;
        } else if (TransactionType.EXCHANGE.equals(ordinal)) {
            return 3;
        } else if (TransactionType.OTC_BUY.equals(ordinal)) {
            return 4;
        } else if (TransactionType.OTC_SELL.equals(ordinal)) {
            return 5;
        } else if (TransactionType.ACTIVITY_AWARD.equals(ordinal)) {
            return 6;
        }else if (TransactionType.PROMOTION_AWARD.equals(ordinal)) {
            return 7;
        }else if (TransactionType.DIVIDEND.equals(ordinal)) {
            return 8;
        }else if (TransactionType.VOTE.equals(ordinal)) {
            return 9;
        }else if (TransactionType.ADMIN_RECHARGE.equals(ordinal)) {
            return 10;
        }else if (TransactionType.MATCH.equals(ordinal)) {
            return 11;
        }else if (TransactionType.ACTIVITY_BUY.equals(ordinal)) {
            return 12;
        }else if (TransactionType.CTC_BUY.equals(ordinal)) {
            return 13;
        }else if (TransactionType.CTC_SELL.equals(ordinal)) {
            return 14;
        }else if (TransactionType.RED_OUT.equals(ordinal)) {
            return 15;
        }else if (TransactionType.RED_IN.equals(ordinal)) {
            return 16;
        }else if (TransactionType.WITHDRAWCODE_OUT.equals(ordinal)){
            return 17;
        }else if (TransactionType.WITHDRAWCODE_IN.equals(ordinal)){
            return 18;
        }else if(TransactionType.CONTRACT_FEE.equals(ordinal)){
            return 19;
        }else if(TransactionType.CONTRACT_PROFIT.equals(ordinal)){
            return 20;
        }else if(TransactionType.CONTRACT_LOSS.equals(ordinal)){
            return 21;
        }else if(TransactionType.OPTION_FAIL.equals(ordinal)){
            return 22;
        }else if(TransactionType.OPTION_FEE.equals(ordinal)){
            return 23;
        }else if(TransactionType.OPTION_REWARD.equals(ordinal)){
            return 24;
        }else if(TransactionType.CONTRACT_AWARD.equals(ordinal)){
            return 25;
        }else if(TransactionType.LEVEL_AWARD.equals(ordinal)){
            return 26;
        }else if(TransactionType.PLATFORM_FEE_AWARD.equals(ordinal)){
            return 27;
        }else if(TransactionType.SECOND_FAIL.equals(ordinal)){
            return 28;
        }else if(TransactionType.SECOND_REWARD.equals(ordinal)){
            return 29;
        }else if(TransactionType.FINANCE_REWARD.equals(ordinal)){
            return 30;
        }else if(TransactionType.SWAP.equals(ordinal)){
            return 31;
        }else {
            return 32;
        }
    }

}

package com.rasio.shared.constant;

public enum LegalWalletState {
    APPLYING("Pengajuan diproses"), COMPLETE("Selesai"), DEFEATED("Gagal");
    String cnName;

    LegalWalletState(String cnName) {
        this.cnName = cnName;
    }
}

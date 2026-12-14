package com.rasio.shared.util;

import java.math.BigDecimal;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 17 Januari 2020
 */
public class BigDecimalUtils {

    /**
     * Presisi bawaan untuk operasi pembagian
     */
    private static final int DEFAULT_DIV_SCALE = 8;

    /**
     * Inisialisasi menggunakan konstruktor BigDecimal yang menerima string.
     *
     * @param v Nilai double
     * @return BigDecimal Objek
     */
    private static BigDecimal createBigDecimal(double v) {
        return new BigDecimal(Double.toString(v));
    }

    /**
     * Menyediakan operasi penjumlahan yang presisi.
     *
     * @param v1 Bilangan yang ditambah
     * @param v2 Bilangan penambah
     * @return Jumlah kedua parameter
     */
    public static BigDecimal add(BigDecimal v1, BigDecimal v2) {
        return v1.add(v2);
    }

    /**
     * Menyediakan operasi penjumlahan yang presisi.
     *
     * @param v1 Bilangan yang ditambah
     * @param v2 Bilangan penambah
     * @return Jumlah kedua parameter
     */
    public static BigDecimal add(double v1, double v2) {
        BigDecimal b1 = createBigDecimal(v1);
        BigDecimal b2 = createBigDecimal(v2);
        return b1.add(b2);
    }

    /**
     * Menyediakan operasi penjumlahan yang presisi.
     *
     * @param v1 Bilangan yang ditambah
     * @param v2 Bilangan penambah
     * @return Jumlah kedua parameter
     */
    public static BigDecimal add(BigDecimal v1, double v2) {
        BigDecimal b2 = createBigDecimal(v2);
        return v1.add(b2);
    }

    /**
     * Menyediakan operasi pengurangan yang presisi.
     *
     * @param v1 Bilangan yang dikurangi
     * @param v2 Bilangan pengurang
     * @return Selisih kedua parameter
     */
    public static BigDecimal sub(double v1, double v2) {
        BigDecimal b1 = createBigDecimal(v1);
        BigDecimal b2 = createBigDecimal(v2);
        return b1.subtract(b2);
    }

    /**
     * Menyediakan operasi pengurangan yang presisi.
     *
     * @param v1 Bilangan yang dikurangi
     * @param v2 Bilangan pengurang
     * @return Selisih kedua parameter
     */
    public static BigDecimal sub(BigDecimal v1, double v2) {
        BigDecimal b2 = createBigDecimal(v2);
        return v1.subtract(b2);
    }

    /**
     * Menyediakan operasi pengurangan yang presisi.
     *
     * @param v1 Bilangan yang dikurangi
     * @param v2 Bilangan pengurang
     * @return Selisih kedua parameter
     */
    public static BigDecimal sub(BigDecimal v1, BigDecimal v2) {
        return v1.subtract(v2);
    }

    /**
     * Menyediakan pembulatan half-up dengan jumlah angka desimal yang ditentukan.
     *
     * @param v     Bilangan yang akan dibulatkan dengan metode half-up
     * @param scale Jumlah angka yang dipertahankan setelah tanda desimal
     * @return Hasil pembulatan half-up
     */
    public static BigDecimal round(double v, int scale) {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale must be a positive integer or zero");
        }
        BigDecimal b = createBigDecimal(v);
        return b.divide(BigDecimal.ONE, scale, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Menyediakan pembulatan half-up dengan jumlah angka desimal yang ditentukan.
     *
     * @param v     Bilangan yang akan dibulatkan dengan metode half-up
     * @param scale Jumlah angka yang dipertahankan setelah tanda desimal
     * @return Hasil pembulatan half-up
     */
    public static BigDecimal round(BigDecimal v, int scale) {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale must be a positive integer or zero");
        }
        return v.divide(BigDecimal.ONE, scale, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Menyediakan operasi perkalian yang presisi.
     *
     * @param v1 Bilangan yang dikalikan
     * @param v2 Bilangan pengali
     * @return Hasil kali kedua parameter
     */
    public static BigDecimal mul(double v1, double v2) {
        BigDecimal b1 = createBigDecimal(v1);
        BigDecimal b2 = createBigDecimal(v2);
        return b1.multiply(b2);
    }

    /**
     * Menyediakan operasi perkalian yang presisi.
     *
     * @param v1 Bilangan yang dikalikan
     * @param v2 Bilangan pengali
     * @return Hasil kali kedua parameter
     */
    public static BigDecimal mul(BigDecimal v1, double v2) {
        BigDecimal b2 = createBigDecimal(v2);
        return v1.multiply(b2);
    }

    /**
     * Menyediakan operasi perkalian yang presisi.
     *
     * @param v1 Bilangan yang dikalikan
     * @param v2 Bilangan pengali
     * @return Hasil kali kedua parameter
     */
    public static BigDecimal mul(BigDecimal v1, BigDecimal v2) {
        return v1.multiply(v2);
    }

    public static BigDecimal mulDown(BigDecimal v1, BigDecimal v2,int x) {
        return v1.multiply(v2).setScale(x,BigDecimal.ROUND_DOWN);
    }
    /**
     * Menyediakan operasi perkalian yang relatif presisi dengan pembulatan half-up hingga delapan angka desimal.
     *
     * @param v1 Bilangan yang dikalikan
     * @param v2 Bilangan pengali
     * @return Hasil kali kedua parameter
     */
    public static BigDecimal mulRound(BigDecimal v1, BigDecimal v2) {
        return mulRound(v1, v2, DEFAULT_DIV_SCALE);
    }

    /**
     * Menyediakan operasi perkalian yang relatif presisi dengan pembulatan half-up hingga v3 angka desimal.
     *
     * @param v1 Bilangan yang dikalikan
     * @param v2 Bilangan pengali
     * @param v3 Jumlah angka desimal yang dipertahankan
     * @return Hasil kali kedua parameter
     */
    public static BigDecimal mulRound(BigDecimal v1, BigDecimal v2, int v3) {
        return round(v1.multiply(v2), v3);
    }

    /**
     * Menyediakan operasi pembagian yang relatif presisi. Jika hasil pembagian tidak habis, parameter scale menentukan jumlah angka desimal yang dipertahankan; sisanya mengikuti pembulatan half-up.
     *
     * @param v1    Bilangan yang dibagi
     * @param v2    Bilangan pembagi
     * @param scale Menentukan jumlah angka yang diperlukan setelah tanda desimal.
     * @return Hasil bagi kedua parameter
     */
    public static BigDecimal div(double v1, double v2, int scale) {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale must be a positive integer or zero");
        }
        BigDecimal b1 = createBigDecimal(v1);
        BigDecimal b2 = createBigDecimal(v2);
        return b1.divide(b2, scale, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Menyediakan operasi pembagian yang relatif presisi. Jika hasil pembagian tidak habis, parameter scale menentukan jumlah angka desimal yang dipertahankan; sisanya mengikuti pembulatan half-up.
     *
     * @param v1    Bilangan yang dibagi
     * @param v2    Bilangan pembagi
     * @param scale Menentukan jumlah angka yang diperlukan setelah tanda desimal.
     * @return Hasil bagi kedua parameter
     */
    public static BigDecimal div(BigDecimal v1, double v2, int scale) {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale must be a positive integer or zero");
        }
        BigDecimal b2 = createBigDecimal(v2);
        return v1.divide(b2, scale, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Menyediakan operasi pembagian yang relatif presisi. Jika hasil pembagian tidak habis, parameter scale menentukan jumlah angka desimal yang dipertahankan; sisanya mengikuti pembulatan half-up.
     *
     * @param v1    Bilangan yang dibagi
     * @param v2    Bilangan pembagi
     * @param scale Menentukan jumlah angka yang diperlukan setelah tanda desimal.
     * @return Hasil bagi kedua parameter
     */
    public static BigDecimal div(BigDecimal v1, BigDecimal v2, int scale) {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale must be a positive integer or zero");
        }
        return v1.divide(v2, scale, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Menyediakan operasi pembagian yang relatif presisi. Jika hasil pembagian tidak habis, secara bawaan hasil dibulatkan dengan metode half-up hingga delapan angka desimal.
     *
     * @param v1 Bilangan yang dibagi
     * @param v2 Bilangan pembagi
     * @return Hasil bagi kedua parameter
     */
    public static BigDecimal div(BigDecimal v1, BigDecimal v2) {
        return v1.divide(v2, DEFAULT_DIV_SCALE, BigDecimal.ROUND_HALF_UP);
    }

    public static BigDecimal divDown(BigDecimal v1, BigDecimal v2) {
        return v1.divide(v2, DEFAULT_DIV_SCALE, BigDecimal.ROUND_DOWN);
    }

    /**
     * Dapatkan suku bunga
     *
     * @param v1
     * @return
     */
    public static BigDecimal getRate(BigDecimal v1) {
        BigDecimal hundred = new BigDecimal("100");
        return div(v1, hundred);
    }

    /**
     * Dapatkan kelipatan
     *
     * @param v1
     * @return
     */
    public static BigDecimal rate(BigDecimal v1) {
        return add(getRate(v1), BigDecimal.ONE);
    }

    /**
     * Bandingkan nilai; kembalikan true jika v1>=v2, jika tidak kembalikan false
     *
     * @param v1
     * @param v2
     * @return
     */
    public static boolean compare(BigDecimal v1, BigDecimal v2) {
        return v1.compareTo(v2) >= 0 ? true : false;
    }

    /**
     * Bandingkan nilai; kembalikan true jika (v1+v2)>=v2, jika tidak kembalikan false
     *
     * @param v1
     * @param v2
     * @param v3
     * @return
     */
    public static boolean compare(BigDecimal v1, BigDecimal v2, BigDecimal v3) {
        return compare(add(v1, v2), v3);
    }

    /**
     * Periksa apakah kedua nilai sama
     *
     * @param v1
     * @param v2
     * @return
     */
    public static boolean isEqual(BigDecimal v1, BigDecimal v2) {
        return v1.compareTo(v2) == 0 ? true : false;
    }
}

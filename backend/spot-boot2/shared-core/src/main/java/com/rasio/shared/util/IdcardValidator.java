package com.rasio.shared.util;


import java.util.regex.Pattern;

/**
 * --Nomor identitas 15 digit: digit ke-7 dan ke-8 adalah tahun lahir (dua digit), ke-9 dan ke-10 adalah bulan lahir, ke-11 dan ke-12 adalah tanggal lahir, dan ke-15 menunjukkan jenis kelamin (ganjil untuk laki-laki, genap untuk perempuan).
 * --Nomor identitas 18 digit
 * : Digit ke-7, ke-8, ke-9, dan ke-10 adalah tahun lahir (empat digit), ke-11 dan ke-12 adalah bulan lahir, ke-13 dan ke-14 adalah tanggal lahir, dan ke-17 menunjukkan jenis kelamin (ganjil untuk laki-laki, genap untuk perempuan).
 *
 * @Author:chenssy
 * @date: 1 Juni 2020 pukul 12:29:41 siang
 *
 */
public class IdcardValidator {

    /**
     * Daftar kode provinsi dan munisipalitas setingkat provinsi: { 11:"Beijing",12:"Tianjin",13:"Hebei",14:"Shanxi",15:"Mongolia Dalam",
     * 21:"Liaoning",22:"Jilin",23:"Heilongjiang",31:"Shanghai",32:"Jiangsu",
     * 33:"Zhejiang",34:"Anhui",35:"Fujian",36:"Jiangxi",37:"Shandong",41:"Henan",
     * 42:"Hubei",43:"Hunan",44:"Guangdong",45:"Guangxi",46:"Hainan",50:"Chongqing",
     * 51:"Sichuan",52:"Guizhou",53:"Yunnan",54:"Tibet",61:"Shaanxi",62:"Gansu",
     * 63:"Qinghai",64:"Ningxia",65:"Xinjiang",71:"Taiwan",81:"Hong Kong",82:"Makau",91:"Luar negeri"}
     */

    // Faktor pembobot tiap digit
    private static int power[] = { 7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2 };

    /**
     * Periksa apakah nomor identitas valid.
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:30:03 siang
     *
     * @param idcard
     * @return
     */
    @SuppressWarnings("static-access")
    public boolean isValidatedAllIdcard(String idcard) {
        return isValidate18Idcard(idcard);
    }

    /**
     *
     <p>
     * Periksa keabsahan nomor identitas 18 digit.
     * </p>
     * Menurut ketentuan Standar Nasional Republik Rakyat Tiongkok GB11643-1999, nomor identitas warga negara merupakan kode gabungan yang terdiri dari tujuh belas digit utama dan satu digit pemeriksa.
     * Urutan dari kiri ke kanan: kode alamat enam digit, kode tanggal lahir delapan digit, kode urut tiga digit, dan satu digit pemeriksa.
     * <p>
     * Kode urut: nomor urut yang diberikan kepada orang yang lahir pada tahun, bulan, dan tanggal yang sama di wilayah dengan kode alamat yang sama. Nomor ganjil untuk laki-laki dan nomor genap untuk perempuan.
     * </p>
     * <p>
     * 1. Digit ke-1 dan ke-2 menunjukkan kode provinsi; 2. Digit ke-3 dan ke-4 menunjukkan kode kota; 3. Digit ke-5 dan ke-6 menunjukkan kode distrik atau kabupaten;
     * 4. Digit ke-7~14 menunjukkan tahun, bulan, dan tanggal lahir; 5. Digit ke-15 dan ke-16 menunjukkan kode kantor polisi setempat;
     * 6. Digit ke-17 menunjukkan jenis kelamin: ganjil untuk laki-laki, genap untuk perempuan;
     * 7. Karakter ke-18 adalah kode pemeriksa, juga disebut kode informasi pribadi. Menurut keterangan ini, kode biasanya dihasilkan secara acak oleh komputer untuk memeriksa keabsahan nomor identitas. Kode dapat berupa angka 0~9 atau terkadang x.
     * </p>
     * <p>
     * Cara menghitung karakter ke-18 (kode pemeriksa): 1. Kalikan masing-masing dari 17 digit pertama nomor identitas dengan koefisien yang berbeda. Koefisien dari digit pertama hingga ketujuh belas berturut-turut: 7 9 10 5 8 4
     * 2 1 6 3 7 9 10 5 8 4 2
     * </p>
     * <p>
     * 2. Jumlahkan hasil perkalian masing-masing dari 17 digit dengan koefisiennya.
     * </p>
     * <p>
     * 3. Bagi jumlah tersebut dengan 11, lalu tentukan sisanya.
     * </p>
     * 4. Sisa pembagian hanya dapat berupa salah satu dari 11 angka berikut: 0 1 2 3 4 5 6 7 8 9 10. Karakter terakhir nomor identitas yang bersesuaian berturut-turut adalah 1 0 X 9 8 7 6 5 4 3
     * 2。
     * <p>
     * 5. Jika sisanya 2, karakter ke-18 nomor identitas berupa angka Romawi Ⅹ. Jika sisanya 10, karakter terakhir adalah 2.
     * </p>
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:31:10 siang
     *
     * @param idcard
     * 					Nomor identitas yang akan divalidasi
     * @return
     */
    public static boolean isValidate18Idcard(String idcard) {
        // Jika panjangnya bukan 18 karakter, kembalikan false.
        if (idcard.length() != 18) {
            return false;
        }
        // Ambil 17 karakter pertama.
        String idcard17 = idcard.substring(0, 17);
        // Ambil karakter ke-18.
        String idcard18Code = idcard.substring(17, 18);
        char c[] = null;
        String checkCode = "";
        // Periksa apakah semuanya berupa digit.
        if (isDigital(idcard17)) {
            c = idcard17.toCharArray();
        } else {
            return false;
        }

        if (null != c) {
            int bit[] = new int[idcard17.length()];
            bit = converCharToInt(c);
            int sum17 = 0;
            sum17 = getPowerSum(bit);
            // Hitung sisa dari jumlah tersebut modulo 11, lalu gunakan hasilnya untuk menentukan kode pemeriksa.
            checkCode = getCheckCodeBySum(sum17);
            if (null == checkCode) {
                return false;
            }
            // Cocokkan karakter ke-18 nomor identitas dengan kode pemeriksa yang dihitung. Jika berbeda, kembalikan false.
            if (!idcard18Code.equalsIgnoreCase(checkCode)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Validasi dasar digit dan panjang nomor identitas 18 digit
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:31:49 siang
     *
     * @param idcard
     * 					Nomor identitas yang akan divalidasi
     * @return
     */
    public static boolean is18Idcard(String idcard) {
        return Pattern.matches("^[1-9]\\d{5}[1-9]\\d{3}((0\\d)|(1[0-2]))(([0|1|2]\\d)|3[0-1])\\d{3}([\\d|x|X]{1})$", idcard);
    }

    /**
     * Validasi digit
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:32:18 siang
     *
     * @param str
     * @return
     */
    private static boolean isDigital(String str) {
        return str == null || "".equals(str) ? false : str.matches("^[0-9]*$");
    }

    /**
     * Kalikan setiap digit nomor identitas dengan faktor pembobot yang sesuai, lalu jumlahkan hasilnya.
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:32:34 siang
     *
     * @param bit
     * @return
     */
    private static int getPowerSum(int[] bit) {
        int sum = 0;
        if (power.length != bit.length) {
            return sum;
        }

        for (int i = 0; i < bit.length; i++) {
            for (int j = 0; j < power.length; j++) {
                if (i == j) {
                    sum = sum + bit[i] * power[j];
                }
            }
        }

        return sum;
    }

    /**
     * Hitung sisa dari jumlah tersebut modulo 11, lalu gunakan hasilnya untuk menentukan kode pemeriksa.
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:32:51 siang
     *
     * @param sum17
     * @return
     */
    private static String getCheckCodeBySum(int sum17) {
        String checkCode = null;
        switch (sum17 % 11) {
            case 10:
                checkCode = "2";
                break;
            case 9:
                checkCode = "3";
                break;
            case 8:
                checkCode = "4";
                break;
            case 7:
                checkCode = "5";
                break;
            case 6:
                checkCode = "6";
                break;
            case 5:
                checkCode = "7";
                break;
            case 4:
                checkCode = "8";
                break;
            case 3:
                checkCode = "9";
                break;
            case 2:
                checkCode = "x";
                break;
            case 1:
                checkCode = "0";
                break;
            case 0:
                checkCode = "1";
                break;
             default:
                 checkCode="";
        }
        return checkCode;
    }

    /**
     * Ubah array karakter menjadi array bilangan bulat.
     *
     * @author : chenssy
     * @date : 1 Juni 2020 pukul 12:33:22 siang
     *
     * @param c
     * @return
     * @throws NumberFormatException
     */
    private static int[] converCharToInt(char[] c) throws NumberFormatException {
        int[] a = new int[c.length];
        int k = 0;
        for (char temp : c) {
            a[k++] = Integer.parseInt(String.valueOf(temp));
        }
        return a;
    }

    /**
     *
     * @param idno
     * @return Nilai yang menunjukkan jenis kelamin pada informasi identitas
     */
    public static int getUserSex(String idno) {
        String sex="1";
        if(idno!=null){
            if(idno.length()>15){
                sex = idno.substring(16, 17);
            }
        }

        return Integer.parseInt(sex) % 2==0 ? 0:1;
    }
}
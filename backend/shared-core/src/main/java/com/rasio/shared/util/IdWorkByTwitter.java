package com.rasio.shared.util;

/**
 * Twitter_Snowflake<br>
 * Struktur SnowFlake sebagai berikut (tiap bagian dipisahkan dengan -):<br>
 * 0 - 0000000000 0000000000 0000000000 0000000000 0 - 00000 - 00000 - 000000000000 <br>
 * 1 bit penanda. Tipe primitif long di Java bertanda, jadi bit tertinggi adalah bit tanda: 0 untuk bilangan positif dan 1 untuk bilangan negatif. Karena ID biasanya positif, bit tertingginya 0.<br>
 * Timestamp 41 bit (presisi milidetik). Yang disimpan bukan timestamp saat ini, melainkan selisih timestamp (timestamp saat ini - timestamp awal),
 * yaitu hasil pengurangan tersebut. Timestamp awal biasanya adalah waktu mulai penggunaan generator ID, yang ditentukan oleh program (lihat properti startTime pada kelas IdWorker di bawah). Timestamp 41 bit dapat digunakan selama 69 tahun; T = (1L << 41) / (1000L * 60 * 60 * 24 * 365) = 69<br>
 * 10 bit untuk identitas mesin dan pusat data; dapat digunakan pada 1024 node, dengan 5 bit untuk datacenterId dan 5 bit untuk workerId.<br>
 * Nomor urut 12 bit menghitung ID dalam satu milidetik. Setiap node dapat menghasilkan 4096 nomor ID per milidetik pada mesin dan timestamp yang sama.<br>
 * Totalnya tepat 64 bit, yaitu satu nilai bertipe Long.<br>
 * Keunggulan SnowFlake: ID secara umum berurutan naik menurut waktu dan tidak bertabrakan dalam sistem terdistribusi karena dibedakan oleh ID pusat data dan ID mesin. SnowFlake juga efisien; dalam pengujian, sekitar 260.000 ID dihasilkan per detik.
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 22 Desember 2020
 */
public class IdWorkByTwitter {

    // ==============================Fields===========================================
    /**
     * Timestamp awal (2017-12-22)
     */
    private final long twepoch = 1513872000000L;

    /**
     * Jumlah bit untuk ID mesin
     */
    private final long workerIdBits = 5L;

    /**
     * Jumlah bit untuk ID pusat data
     */
    private final long datacenterIdBits = 5L;

    /**
     * ID mesin maksimum yang didukung adalah 31 (algoritme pergeseran bit ini cepat menghitung nilai desimal maksimum yang dapat direpresentasikan oleh sejumlah bit).
     */
    private final long maxWorkerId = -1L ^ (-1L << workerIdBits);

    /**
     * ID pusat data maksimum yang didukung adalah 31.
     */
    private final long maxDatacenterId = -1L ^ (-1L << datacenterIdBits);

    /**
     * Jumlah bit nomor urut di dalam ID
     */
    private final long sequenceBits = 12L;

    /**
     * Geser ID mesin 12 bit ke kiri.
     */
    private final long workerIdShift = sequenceBits;

    /**
     * Geser ID pusat data 17 bit (12+5) ke kiri.
     */
    private final long datacenterIdShift = sequenceBits + workerIdBits;

    /**
     * Geser timestamp 22 bit (5+5+12) ke kiri.
     */
    private final long timestampLeftShift = sequenceBits + workerIdBits + datacenterIdBits;

    /**
     * Masker bit untuk membuat nomor urut, yaitu 4095 (0b111111111111=0xfff=4095).
     */
    private final long sequenceMask = -1L ^ (-1L << sequenceBits);

    /**
     * ID mesin pekerja (0~31)
     */
    private long workerId;

    /**
     * ID pusat data (0~31)
     */
    private long datacenterId;

    /**
     * Nomor urut dalam satu milidetik (0~4095)
     */
    private long sequence = 0L;

    /**
     * Timestamp pembuatan ID terakhir
     */
    private long lastTimestamp = -1L;

    //==============================Constructors=====================================

    /**
     * Konstruktor
     *
     * @param workerId     ID pekerja (0~31)
     * @param datacenterId ID pusat data (0~31)
     */
    public IdWorkByTwitter(long workerId, long datacenterId) {
        if (workerId > maxWorkerId || workerId < 0) {
            throw new IllegalArgumentException(String.format("worker Id canWithdraw't be greater than %d or less than 0", maxWorkerId));
        }
        if (datacenterId > maxDatacenterId || datacenterId < 0) {
            throw new IllegalArgumentException(String.format("datacenter Id canWithdraw't be greater than %d or less than 0", maxDatacenterId));
        }
        this.workerId = workerId;
        this.datacenterId = datacenterId;
    }

    // ==============================Methods==========================================

    /**
     * Ambil ID berikutnya (metode ini aman digunakan lintas thread).
     *
     * @return SnowflakeId
     */
    public synchronized long nextId() {
        long timestamp = timeGen();

        //Jika waktu saat ini lebih kecil dari timestamp pembuatan ID terakhir, berarti jam sistem mundur. Lempar eksepsi.
        if (timestamp < lastTimestamp) {
            throw new RuntimeException(
                    String.format("Clock moved backwards.  Refusing to generate id for %d milliseconds", lastTimestamp - timestamp));
        }

        //Jika ID dibuat pada milidetik yang sama, lanjutkan nomor urut dalam milidetik tersebut.
        if (lastTimestamp == timestamp) {
            sequence = (sequence + 1) & sequenceMask;
            //Nomor urut dalam milidetik melampaui batas.
            if (sequence == 0) {
                //Blokir hingga milidetik berikutnya untuk memperoleh timestamp baru.
                timestamp = tilNextMillis(lastTimestamp);
            }
        }
        //Saat timestamp berubah, reset nomor urut dalam milidetik.
        else {
            sequence = 0L;
        }

        //Timestamp pembuatan ID terakhir
        lastTimestamp = timestamp;

        //Geser bit dan gabungkan dengan operasi OR bitwise untuk membentuk ID 64 bit.
        return ((timestamp - twepoch) << timestampLeftShift)
                | (datacenterId << datacenterIdShift)
                | (workerId << workerIdShift)
                | sequence;
    }

    /**
     * Blokir hingga milidetik berikutnya, sampai timestamp baru diperoleh.
     *
     * @param lastTimestamp Timestamp pembuatan ID terakhir
     * @return Timestamp saat ini
     */
    protected long tilNextMillis(long lastTimestamp) {
        long timestamp = timeGen();
        while (timestamp <= lastTimestamp) {
            timestamp = timeGen();
        }
        return timestamp;
    }

    /**
     * Kembalikan waktu saat ini dalam milidetik.
     *
     * @return Waktu saat ini (milidetik)
     */
    protected long timeGen() {
        return System.currentTimeMillis();
    }

    //==============================Test=============================================

    /**
     * Pengujian
     */
    /*public static void main(String[] args) {
        IdWorkByTwitter idWorker = new IdWorkByTwitter(0, 0);
        for (int i = 0; i < 100; i++) {
            long id = idWorker.nextId();
            //System.out.println(Long.toBinaryString(id));
            System.out.println(id);
        }
    }*/
}
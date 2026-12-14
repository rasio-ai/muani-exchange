package com.rasio.shared.util;


import org.springframework.data.redis.core.RedisConnectionUtils;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * @Description:
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Date: 2019/11/6 2:33 PM
 */
@Component
public class RedisUtil {
    private RedisTemplate<String, Object> redisTemplate;

    public void setRedisTemplate(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }
    //=============================common============================
    /**
     * Tentukan masa berlaku cache.
     * @param key Kunci
     * @param time Waktu (detik)
     * @return
     */
    public boolean expire(String key,long time){
        try {
            if(time>0){
                try {
                    redisTemplate.expire(key, time, TimeUnit.SECONDS);
                } finally {
                    RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
                }
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Ambil waktu kedaluwarsa berdasarkan key.
     * @param key Kunci tidak boleh null.
     * @return Waktu (detik). Nilai 0 berarti berlaku tanpa batas waktu.
     */
    public long getExpire(String key){
        try {
            return redisTemplate.getExpire(key,TimeUnit.SECONDS);
        } finally {
            RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
        }
    }

    /**
     * Periksa apakah key ada.
     * @param key Kunci
     * @return true Ada; false jika tidak ada.
     */
    public boolean hasKey(String key){
        try {
            return redisTemplate.hasKey(key);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Hapus cache.
     * @param key Bisa menerima satu nilai atau lebih.
     */
    @SuppressWarnings("unchecked")
    public void delete(String ... key){
        if(key!=null&&key.length>0){
            try {
                if(key.length==1){
                    redisTemplate.delete(key[0]);
                }else{
                    // S2: Spring Data Redis 2.x: delete(Collection<K>) -> List<String> bertipe (sebelumnya raw List<?> dari arrayToList)
                    redisTemplate.delete(java.util.Arrays.asList(key));
                }
            } finally {
                RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
            }
        }
    }

    //============================String=============================
    /**
     * Ambil data dari cache biasa.
     * @param key Kunci
     * @return Nilai
     */
    public Object get(String key){
        Object object ;
        try {
            if(key==null){
                object = null;
            }else {
                 object =  redisTemplate.opsForValue().get(key);
            }
        } finally {
            RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
        }
        return object;
    }


    public String getString(String key){
        String object ;
        try {
            if(key==null){
                object = null;
            }else {
                object = redisTemplate.opsForValue().get(key).toString();
            }
        } finally {
            RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
        }
        return object;
    }

    /**
     * Simpan data ke cache biasa.
     * @param key Kunci
     * @param value Nilai
     * @return true jika berhasil, false jika gagal
     */
    public boolean set(String key,Object value) {
        try {
            redisTemplate.opsForValue().set(key, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        } finally {
            RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
        }

    }

    /**
     * Simpan data ke cache biasa dan atur masa berlakunya.
     * @param key Kunci
     * @param value Nilai
     * @param time Waktu (detik). time harus lebih besar dari 0. Jika time kurang dari atau sama dengan 0, masa berlaku tidak dibatasi.
     * @return true jika berhasil, false jika gagal
     */
    public boolean set(String key,Object value,long time){
        try {
            if(time>0){
                try {
                    redisTemplate.opsForValue().set(key, value, time, TimeUnit.SECONDS);
                } finally {
                    RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
                }
            }else{
                set(key, value);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan data ke cache biasa serta atur durasi dan satuan waktunya.
     * @param key Kunci
     * @param value Nilai
     * @param time Waktu kedaluwarsa
     * @param timeUnit Satuan waktu
     * @return
     */
    public boolean set(String key,Object value,long time,TimeUnit timeUnit){
        try {
            if(time>0){
                redisTemplate.opsForValue().set(key, value, time, timeUnit);
                RedisConnectionUtils.unbindConnection(redisTemplate.getConnectionFactory());
            }else{
                set(key, value);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Tambah nilai.
     * @param key Kunci
     * @param delta Besaran penambahan (lebih besar dari 0)
     * @return
     */
    public long incr(String key, long delta){
        if(delta<0){
            throw new RuntimeException("Nilai penambahan harus lebih besar dari 0");
        }
        return redisTemplate.opsForValue().increment(key, delta);
    }

    /**
     * Kurangi nilai.
     * @param key Kunci
     * @param delta Besaran pengurangan (kurang dari 0)
     * @return
     */
    public long decr(String key, long delta){
        if(delta<0){
            throw new RuntimeException("Nilai pengurangan harus lebih besar dari 0");
        }
        return redisTemplate.opsForValue().increment(key, -delta);
    }

    //================================Map=================================
    /**
     * HashGet
     * @param key Kunci tidak boleh null.
     * @param item Item tidak boleh null.
     * @return Nilai
     */
    public Object hget(String key,String item){
        return redisTemplate.opsForHash().get(key, item);
    }

    /**
     * Ambil semua pasangan kunci dan nilai yang terkait dengan hashKey.
     * @param key Kunci
     * @return Beberapa pasangan kunci dan nilai yang terkait
     */
    public Map<Object,Object> hmget(String key){
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * HashSet
     * @param key Kunci
     * @param map Berkaitan dengan beberapa pasangan kunci dan nilai.
     * @return true Berhasil; false jika gagal.
     */
    public boolean hmset(String key, Map<String,Object> map){
        try {
            redisTemplate.opsForHash().putAll(key, map);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan nilai hash (HashSet) dan atur masa berlakunya.
     * @param key Kunci
     * @param map Berkaitan dengan beberapa pasangan kunci dan nilai.
     * @param time Waktu (detik)
     * @return true jika berhasil, false jika gagal
     */
    public boolean hmset(String key, Map<String,Object> map, long time){
        try {
            redisTemplate.opsForHash().putAll(key, map);
            if(time>0){
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan data ke tabel hash. Buat tabel jika belum ada.
     * @param key Kunci
     * @param item Item
     * @param value Nilai
     * @return true Berhasil; false jika gagal.
     */
    public boolean hset(String key,String item,Object value) {
        try {
            redisTemplate.opsForHash().put(key, item, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan data ke tabel hash. Buat tabel jika belum ada.
     * @param key Kunci
     * @param item Item
     * @param value Nilai
     * @param time Waktu (detik). Jika tabel hash sudah memiliki masa berlaku, nilai ini akan menggantikannya.
     * @return true Berhasil; false jika gagal.
     */
    public boolean hset(String key,String item,Object value,long time) {
        try {
            redisTemplate.opsForHash().put(key, item, value);
            if(time>0){
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Hapus nilai dari tabel hash.
     * @param key Kunci tidak boleh null.
     * @param item Bisa menerima beberapa item. Item tidak boleh null.
     */
    public void hdel(String key, Object... item){
        redisTemplate.opsForHash().delete(key,item);
    }

    /**
     * Periksa apakah tabel hash memiliki nilai untuk item ini.
     * @param key Kunci tidak boleh null.
     * @param item Item tidak boleh null.
     * @return true Ada; false jika tidak ada.
     */
    public boolean hHasKey(String key, String item){
        return redisTemplate.opsForHash().hasKey(key, item);
    }

    /**
     * Tambah nilai dalam hash. Jika item belum ada, buat item baru, lalu kembalikan nilai hasil penambahan.
     * @param key Kunci
     * @param item Item
     * @param by Besaran penambahan (lebih besar dari 0)
     * @return
     */
    public double hincr(String key, String item,double by){
        return redisTemplate.opsForHash().increment(key, item, by);
    }

    /**
     * Kurangi nilai dalam hash.
     * @param key Kunci
     * @param item Item
     * @param by Besaran pengurangan (kurang dari 0)
     * @return
     */
    public double hdecr(String key, String item,double by){
        return redisTemplate.opsForHash().increment(key, item,-by);
    }

    //============================set=============================
    /**
     * Ambil semua nilai dalam Set berdasarkan key.
     * @param key Kunci
     * @return
     */
    public Set<Object> sGet(String key){
        try {
            return redisTemplate.opsForSet().members(key);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Periksa apakah value ada dalam set.
     * @param key Kunci
     * @param value Nilai
     * @return true Ada; false jika tidak ada.
     */
    public boolean sHasKey(String key,Object value){
        try {
            return redisTemplate.opsForSet().isMember(key, value);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan data ke cache set.
     * @param key Kunci
     * @param values Nilai; bisa lebih dari satu
     * @return Jumlah yang berhasil diproses
     */
    public long sSet(String key, Object...values) {
        try {
            return redisTemplate.opsForSet().add(key, values);
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * Simpan data set ke cache.
     * @param key Kunci
     * @param time Waktu (detik)
     * @param values Nilai; bisa lebih dari satu
     * @return Jumlah yang berhasil diproses
     */
    public long sSetAndTime(String key,long time,Object...values) {
        try {
            Long count = redisTemplate.opsForSet().add(key, values);
            if(time>0) {
                expire(key, time);
            }
            return count;
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * Ambil jumlah elemen di cache set.
     * @param key Kunci
     * @return
     */
    public long sGetSetSize(String key){
        try {
            return redisTemplate.opsForSet().size(key);
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * Hapus elemen yang bernilai value.
     * @param key Kunci
     * @param values Nilai; bisa lebih dari satu
     * @return Jumlah elemen yang dihapus
     */
    public long setRemove(String key, Object ...values) {
        try {
            Long count = redisTemplate.opsForSet().remove(key, values);
            return count;
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }
    //===============================list=================================

    /**
     * Ambil isi cache list.
     * @param key Kunci
     * @param start Awal
     * @param end Akhir; rentang 0 sampai -1 mencakup semua nilai.
     * @return
     */
    public List<Object> lGet(String key,long start, long end){
        try {
            return redisTemplate.opsForList().range(key, start, end);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Ambil panjang cache list.
     * @param key Kunci
     * @return
     */
    public long lGetListSize(String key){
        try {
            return redisTemplate.opsForList().size(key);
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * Ambil nilai dari list berdasarkan indeks.
     * @param key Kunci
     * @param index Indeks: jika index>=0, 0 adalah elemen pertama, 1 adalah elemen kedua, dan seterusnya. Jika index<0, -1 adalah elemen terakhir, -2 adalah elemen kedua dari akhir, dan seterusnya.
     * @return
     */
    public Object lGetIndex(String key,long index){
        try {
            return redisTemplate.opsForList().index(key, index);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Simpan list ke cache.
     * @param key Kunci
     * @param value Nilai
     * @return
     */
    public boolean lSet(String key, Object value) {
        try {
            redisTemplate.opsForList().rightPush(key, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan list ke cache.
     * @param key Kunci
     * @param value Nilai
     * @param time Waktu (detik)
     * @return
     */
    public boolean lSet(String key, Object value, long time) {
        try {
            redisTemplate.opsForList().rightPush(key, value);
            if (time > 0){
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan list ke cache.
     * @param key Kunci
     * @param value Nilai
     * @return
     */
    public boolean lSet(String key, List<Object> value) {
        try {
            redisTemplate.opsForList().rightPushAll(key, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Simpan list ke cache.
     * @param key Kunci
     * @param value Nilai
     * @param time Waktu (detik)
     * @return
     */
    public boolean lSet(String key, List<Object> value, long time) {
        try {
            redisTemplate.opsForList().rightPushAll(key, value);
            if (time > 0) {
                expire(key, time);
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Ubah satu elemen list berdasarkan indeks.
     * @param key Kunci
     * @param index Indeks
     * @param value Nilai
     * @return
     */
    public boolean lUpdateIndex(String key, long index,Object value) {
        try {
            redisTemplate.opsForList().set(key, index, value);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Hapus N elemen yang bernilai value.
     * @param key Kunci
     * @param count Jumlah elemen yang akan dihapus
     * @param value Nilai
     * @return Jumlah elemen yang dihapus
     */
    public long lRemove(String key,long count,Object value) {
        try {
            Long remove = redisTemplate.opsForList().remove(key, count, value);
            return remove;
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }
}

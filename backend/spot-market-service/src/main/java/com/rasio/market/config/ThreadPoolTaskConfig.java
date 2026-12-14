package com.rasio.market.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Konfigurasi kumpulan thread
 * @author zhh
 *
 */
@Configuration
@EnableAsync
public class ThreadPoolTaskConfig {

/** 
 *   Secara default, kumpulan thread yang baru dibuat berisi 0 thread. Saat tugas pertama tiba, satu thread dibuat untuk menjalankannya
 *    Ketika jumlah thread mencapai corePoolSize, masukkan tugas yang baru tiba ke antrean penyangga
 *  Jika antrean penuh, buat thread tambahan. Jika jumlah thread mencapai atau melebihi maxPoolSize, terapkan kebijakan penolakan tugas 
 */

    /** Jumlah thread inti (jumlah thread default) */
    private static final int corePoolSize = 20;
    /** Jumlah maksimum thread */
    private static final int maxPoolSize = 100;
    /** Durasi thread boleh menganggur (satuan default: detik) */
    private static final int keepAliveTime = 10;
    /** Kapasitas antrean penyangga */
    private static final int queueCapacity = 200;
    /** Awalan nama kumpulan thread */
    private static final String threadNamePrefix = "Async-Service-";

    @Bean("taskExecutor") // Nama bean, secara default memakai nama metode dengan huruf awal kecil
    public ThreadPoolTaskExecutor taskExecutor(){
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);   
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAliveTime);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.setThreadNamePrefix("myExecutor--");
        // Kebijakan kumpulan thread untuk menangani tugas yang ditolak
        // CallerRunsPolicy: Thread pemanggil (thread yang mengirimkan tugas) menjalankan tugas tersebut
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // Inisialisasi
        executor.initialize();
        return executor;

//        ThreadPoolTaskExecutor taskExecutor = new ThreadPoolTaskExecutor();
//        //Atur parameter kumpulan thread
//        taskExecutor.setCorePoolSize(10);
//        taskExecutor.setMaxPoolSize(50);
//        taskExecutor.setQueueCapacity(200);
//        taskExecutor.setKeepAliveSeconds(60);
//        taskExecutor.setThreadNamePrefix("myExecutor--");
//        taskExecutor.setWaitForTasksToCompleteOnShutdown(true);
//        taskExecutor.setAwaitTerminationSeconds(60);
//        //Ubah kebijakan penolakan agar tugas dijalankan oleh thread saat ini
//        taskExecutor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
//        //Inisialisasi kumpulan thread
//        taskExecutor.initialize();
    }
}
package com.rasio.otc.config;

import com.alibaba.druid.support.http.WebStatFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-12-25
 */
@Configuration
public class DruidConfig {
    /**
     * Daftarkan filterRegistrationBean
     * @return
     */
    @Bean
    public FilterRegistrationBean druidStatFilter(){
        FilterRegistrationBean filterRegistrationBean = new FilterRegistrationBean(new WebStatFilter());
        //Tambahkan aturan filter.
        filterRegistrationBean.addUrlPatterns("/*");
        //Format yang dikecualikan dari filter.
        filterRegistrationBean.addInitParameter("exclusions","*.js,*.gif,*.jpg,*.png,*.css,*.ico");
        return filterRegistrationBean;
    }
}

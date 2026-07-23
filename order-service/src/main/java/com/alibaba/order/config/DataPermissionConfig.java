package com.alibaba.order.config;

import com.alibaba.order.common.context.DataPermissionFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataPermissionConfig {
    @Bean
    public FilterRegistrationBean<DataPermissionFilter> dataPermissionFilter() {
        FilterRegistrationBean<DataPermissionFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new DataPermissionFilter());
        registration.setOrder(1);
        registration.addUrlPatterns("/*");
        return registration;
    }
}

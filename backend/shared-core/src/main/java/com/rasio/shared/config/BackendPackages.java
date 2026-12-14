package com.rasio.shared.config;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;

import java.util.Map;

/** Keep Spring Data's implicit scan aligned with the application's component scan. */
public final class BackendPackages implements ImportBeanDefinitionRegistrar {
    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        Map<String, Object> app = metadata.getAnnotationAttributes(SpringBootApplication.class.getName());
        if (app == null || ((String[]) app.get("scanBasePackages")).length == 0) {
            throw new IllegalStateException("BackendPackages requires explicit application scan roots");
        }
        AutoConfigurationPackages.register(registry, (String[]) app.get("scanBasePackages"));
    }
}

package com.solargrid.solargrid_iq.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class LocalDatabaseSafetyConfiguration {
    @Bean
    static BeanFactoryPostProcessor requireLocalMySql(Environment environment) {
        String datasourceUrl = environment.getProperty("spring.datasource.url");
        String expectedPrefix = "jdbc:mysql://localhost:3306/solargrid_db";
        if (datasourceUrl == null
                || !datasourceUrl.startsWith(expectedPrefix)
                || (datasourceUrl.length() > expectedPrefix.length()
                        && datasourceUrl.charAt(expectedPrefix.length()) != '?')) {
            throw new IllegalStateException(
                    "This application is configured to update only local MySQL solargrid_db.");
        }
        return beanFactory -> {
        };
    }
}

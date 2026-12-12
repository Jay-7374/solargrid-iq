package com.solargrid.solargrid_iq.config;

import com.solargrid.solargrid_iq.security.DisabledAccountInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfiguration implements WebMvcConfigurer {
    private final DisabledAccountInterceptor disabledAccountInterceptor;

    public WebMvcConfiguration(DisabledAccountInterceptor disabledAccountInterceptor) {
        this.disabledAccountInterceptor = disabledAccountInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(disabledAccountInterceptor)
                .addPathPatterns(
                        "/dashboard", "/dashboard/**",
                        "/analysis", "/analysis/**",
                        "/sites/**", "/alerts/**", "/snapshot/**", "/readings/**");
    }
}

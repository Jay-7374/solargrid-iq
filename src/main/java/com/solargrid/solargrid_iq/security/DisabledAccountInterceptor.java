package com.solargrid.solargrid_iq.security;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

@Component
public class DisabledAccountInterceptor implements HandlerInterceptor {
    private final AppUserRepository userRepository;

    public DisabledAccountInterceptor(AppUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !hasUserRole(authentication) || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)) {
            return true;
        }

        AppUser user = userRepository.findById(principal.getId()).orElse(null);
        if (user == null || !user.isEnabled()) {
            response.sendRedirect(request.getContextPath() + "/restricted");
            return false;
        }
        return true;
    }

    private boolean hasUserRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_USER"::equals);
    }
}

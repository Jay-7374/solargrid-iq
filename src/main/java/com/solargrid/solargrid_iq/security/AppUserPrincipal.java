package com.solargrid.solargrid_iq.security;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class AppUserPrincipal implements UserDetails {
    private final Long id;
    private final String username;
    private final String password;
    private final boolean accountEnabled;
    private final UserRole role;

    public AppUserPrincipal(AppUser user) {
        id = user.getId();
        username = user.getUsername();
        password = user.getPassword();
        accountEnabled = user.isEnabled();
        role = user.getRole();
    }

    public Long getId() {
        return id;
    }

    public UserRole getRole() {
        return role;
    }

    public boolean isAccountEnabled() {
        return accountEnabled;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}

package com.solargrid.solargrid_iq.service;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AccountService {
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountService(AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AppUser registerUser(String rawUsername, String rawPassword) {
        String username = normalizeUsername(rawUsername);
        if (username.length() < 3 || username.length() > 64) {
            throw new IllegalArgumentException("Username must be between 3 and 64 characters.");
        }
        if (!username.matches("[a-z0-9._-]+")) {
            throw new IllegalArgumentException("Use only letters, numbers, dots, underscores, and hyphens.");
        }
        if (rawPassword == null
                || rawPassword.length() < 8
                || rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters and no more than 72 UTF-8 bytes.");
        }
        if (userRepository.findByUsernameIgnoreCase(username).isPresent()) {
            throw new UsernameAlreadyExistsException();
        }

        return userRepository.save(new AppUser(
                username,
                passwordEncoder.encode(rawPassword),
                UserRole.USER));
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    public static class UsernameAlreadyExistsException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}

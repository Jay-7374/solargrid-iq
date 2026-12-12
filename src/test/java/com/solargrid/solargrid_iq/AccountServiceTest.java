package com.solargrid.solargrid_iq;

import com.solargrid.solargrid_iq.model.AppUser;
import com.solargrid.solargrid_iq.model.UserRole;
import com.solargrid.solargrid_iq.repository.AppUserRepository;
import com.solargrid.solargrid_iq.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountServiceTest {
    @Test
    void registrationAlwaysCreatesHashedUserRoleAccount() {
        AppUserRepository userRepository = mock(AppUserRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        when(userRepository.findByUsernameIgnoreCase("new_user")).thenReturn(Optional.empty());
        when(userRepository.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AccountService accountService = new AccountService(userRepository, encoder);

        AppUser registered = accountService.registerUser(" New_User ", "long-password");

        assertEquals("new_user", registered.getUsername());
        assertEquals(UserRole.USER, registered.getRole());
        assertFalse(registered.getPassword().equals("long-password"));
        assertTrue(encoder.matches("long-password", registered.getPassword()));
    }

    @Test
    void registrationRejectsDuplicateUsername() {
        AppUserRepository userRepository = mock(AppUserRepository.class);
        when(userRepository.findByUsernameIgnoreCase("existing")).thenReturn(Optional.of(new AppUser()));
        AccountService accountService = new AccountService(userRepository, new BCryptPasswordEncoder());

        assertThrows(
                AccountService.UsernameAlreadyExistsException.class,
                () -> accountService.registerUser("existing", "long-password"));
        verify(userRepository, org.mockito.Mockito.never()).save(any(AppUser.class));
    }
}

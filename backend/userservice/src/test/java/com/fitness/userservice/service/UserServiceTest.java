package com.fitness.userservice.service;

import com.fitness.userservice.dto.ResgisterRequest;
import com.fitness.userservice.dto.UserResponse;
import com.fitness.userservice.model.User;
import com.fitness.userservice.model.UserRole;
import com.fitness.userservice.respository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Plain unit tests for {@link UserService}. The JPA repository is mocked, so no
 * database is involved.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    private ResgisterRequest request;

    @BeforeEach
    void setUp() {
        request = new ResgisterRequest();
        request.setEmail("jane@example.com");
        request.setPassword("supersecret");
        request.setKeycloakId("kc-123");
        request.setFirstName("Jane");
        request.setLastName("Doe");
    }

    @Test
    void register_newEmail_savesUserAndReturnsResponse() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User toSave = invocation.getArgument(0);
            toSave.setId("user-1");
            return toSave;
        });

        UserResponse response = userService.register(request);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getValue().getKeycloakId()).isEqualTo("kc-123");
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.USER);

        assertThat(response.getId()).isEqualTo("user-1");
        assertThat(response.getEmail()).isEqualTo("jane@example.com");
        assertThat(response.getFirstName()).isEqualTo("Jane");
    }

    @Test
    void register_existingEmail_returnsExistingUserWithoutSaving() {
        User existing = new User();
        existing.setId("user-existing");
        existing.setEmail("jane@example.com");
        existing.setKeycloakId("kc-existing");
        existing.setFirstName("Jane");
        existing.setLastName("Doe");
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);
        when(userRepository.findByEmail("jane@example.com")).thenReturn(existing);

        UserResponse response = userService.register(request);

        assertThat(response.getId()).isEqualTo("user-existing");
        assertThat(response.getKeycloakId()).isEqualTo("kc-existing");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void getUserProfile_unknownId_throwsUserNotFound() {
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserProfile("missing"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("User not found");
    }
}

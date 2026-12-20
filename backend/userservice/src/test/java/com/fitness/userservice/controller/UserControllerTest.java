package com.fitness.userservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.userservice.dto.ResgisterRequest;
import com.fitness.userservice.dto.UserResponse;
import com.fitness.userservice.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web layer slice test for {@link UserController}. Only the MVC infrastructure is
 * started; {@link UserService} (and therefore PostgreSQL) is replaced by a mock.
 */
@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    private static ResgisterRequest validRequest() {
        ResgisterRequest request = new ResgisterRequest();
        request.setEmail("jane@example.com");
        request.setPassword("supersecret");
        request.setKeycloakId("kc-123");
        request.setFirstName("Jane");
        request.setLastName("Doe");
        return request;
    }

    @Test
    void register_validRequest_returnsOkWithUserResponse() throws Exception {
        UserResponse response = new UserResponse();
        response.setId("user-1");
        response.setEmail("jane@example.com");
        response.setKeycloakId("kc-123");
        when(userService.register(any(ResgisterRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-1"))
                .andExpect(jsonPath("$.email").value("jane@example.com"))
                .andExpect(jsonPath("$.keycloakId").value("kc-123"));
    }

    @Test
    void register_invalidEmail_returnsBadRequestAndDoesNotCallService() throws Exception {
        ResgisterRequest request = validRequest();
        request.setEmail("not-an-email");

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(userService, never()).register(any(ResgisterRequest.class));
    }

    @Test
    void register_passwordShorterThanEightCharacters_returnsBadRequest() throws Exception {
        ResgisterRequest request = validRequest();
        request.setPassword("short");

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(userService, never()).register(any(ResgisterRequest.class));
    }

    @Test
    void validateUser_knownKeycloakId_returnsTrue() throws Exception {
        when(userService.existsByUserId(anyString())).thenReturn(true);

        mockMvc.perform(get("/api/users/{userId}/validate", "kc-123"))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        verify(userService).existsByUserId("kc-123");
    }
}

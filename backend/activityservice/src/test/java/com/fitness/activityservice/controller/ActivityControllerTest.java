package com.fitness.activityservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.activityservice.dto.ActivityRequest;
import com.fitness.activityservice.dto.ActivityResponse;
import com.fitness.activityservice.model.ActivityType;
import com.fitness.activityservice.service.ActivityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.mockito.ArgumentCaptor;

/**
 * Web layer slice test for {@link ActivityController}. {@link ActivityService} is
 * mocked, so neither MongoDB nor RabbitMQ is touched.
 */
@WebMvcTest(ActivityController.class)
class ActivityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ActivityService activityService;

    private static ActivityRequest activityRequest() {
        ActivityRequest request = new ActivityRequest();
        request.setType(ActivityType.RUNNING);
        request.setDuration(30);
        request.setCaloriesBurned(300);
        request.setStartTime(LocalDateTime.of(2026, 1, 1, 7, 30));
        return request;
    }

    @Test
    void trackActivity_withUserIdHeader_usesHeaderAsUserIdAndReturnsOk() throws Exception {
        ActivityResponse response = new ActivityResponse();
        response.setId("activity-1");
        response.setUserId("kc-from-gateway");
        when(activityService.trackActivity(any(ActivityRequest.class))).thenReturn(response);

        // The body carries a different user id on purpose: the controller must prefer the header
        // set by the gateway from the validated JWT.
        ActivityRequest body = activityRequest();
        body.setUserId("kc-spoofed-in-body");

        mockMvc.perform(post("/api/activities")
                        .header("X-User-ID", "kc-from-gateway")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("activity-1"));

        ArgumentCaptor<ActivityRequest> captured = ArgumentCaptor.forClass(ActivityRequest.class);
        verify(activityService).trackActivity(captured.capture());
        assertThat(captured.getValue().getUserId()).isEqualTo("kc-from-gateway");
    }

    @Test
    void getUserActivities_missingUserIdHeader_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/activities"))
                .andExpect(status().isBadRequest());
    }
}

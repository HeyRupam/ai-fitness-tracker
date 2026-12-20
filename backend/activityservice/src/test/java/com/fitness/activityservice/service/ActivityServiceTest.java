package com.fitness.activityservice.service;

import com.fitness.activityservice.ActivityRepository;
import com.fitness.activityservice.dto.ActivityRequest;
import com.fitness.activityservice.dto.ActivityResponse;
import com.fitness.activityservice.model.Activity;
import com.fitness.activityservice.model.ActivityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Plain unit tests for {@link ActivityService}. MongoDB, RabbitMQ and the remote
 * user-service call are all mocked.
 */
@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {

    private static final String EXCHANGE = "fitness.exchange";
    private static final String ROUTING_KEY = "activity.tracking";

    @Mock
    private ActivityRepository activityRepository;

    @Mock
    private UserValidationService userValidationService;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private ActivityService activityService;

    private ActivityRequest request;

    @BeforeEach
    void setUp() {
        // @Value fields are not populated outside a Spring context.
        ReflectionTestUtils.setField(activityService, "exchange", EXCHANGE);
        ReflectionTestUtils.setField(activityService, "routingKey", ROUTING_KEY);

        request = new ActivityRequest();
        request.setUserId("kc-123");
        request.setType(ActivityType.RUNNING);
        request.setDuration(30);
        request.setCaloriesBurned(300);
        request.setStartTime(LocalDateTime.of(2026, 1, 1, 7, 30));
        request.setAdditionalMetrics(Map.of("distanceKm", 5.2));
    }

    private Activity savedActivity() {
        return Activity.builder()
                .id("activity-1")
                .userId("kc-123")
                .type(ActivityType.RUNNING)
                .duration(30)
                .caloriesBurned(300)
                .startTime(request.getStartTime())
                .additionalMetrics(request.getAdditionalMetrics())
                .build();
    }

    @Test
    void trackActivity_validUser_savesActivityAndPublishesEvent() {
        when(userValidationService.validateUser("kc-123")).thenReturn(true);
        when(activityRepository.save(any(Activity.class))).thenReturn(savedActivity());

        ActivityResponse response = activityService.trackActivity(request);

        verify(activityRepository).save(any(Activity.class));

        ArgumentCaptor<Activity> published = ArgumentCaptor.forClass(Activity.class);
        verify(rabbitTemplate).convertAndSend(eq(EXCHANGE), eq(ROUTING_KEY), published.capture());
        assertThat(published.getValue().getId()).isEqualTo("activity-1");
        assertThat(published.getValue().getUserId()).isEqualTo("kc-123");

        assertThat(response.getId()).isEqualTo("activity-1");
        assertThat(response.getType()).isEqualTo(ActivityType.RUNNING);
        assertThat(response.getCaloriesBurned()).isEqualTo(300);
    }

    @Test
    void trackActivity_invalidUser_throwsAndDoesNotSaveOrPublish() {
        when(userValidationService.validateUser("kc-123")).thenReturn(false);

        assertThatThrownBy(() -> activityService.trackActivity(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Invalid user id: kc-123");

        verify(activityRepository, never()).save(any(Activity.class));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void trackActivity_whenPublishFails_stillReturnsSavedActivity() {
        when(userValidationService.validateUser("kc-123")).thenReturn(true);
        when(activityRepository.save(any(Activity.class))).thenReturn(savedActivity());
        doThrow(new AmqpException("broker down"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Activity.class));

        ActivityResponse response = activityService.trackActivity(request);

        assertThat(response.getId()).isEqualTo("activity-1");
    }

    @Test
    void getUserActivities_existingUser_returnsMappedResponses() {
        when(activityRepository.findByUserId("kc-123")).thenReturn(List.of(savedActivity()));

        List<ActivityResponse> responses = activityService.getUserActivities("kc-123");

        assertThat(responses).hasSize(1);
        assertThat(responses.getFirst().getId()).isEqualTo("activity-1");
        assertThat(responses.getFirst().getUserId()).isEqualTo("kc-123");
    }

    @Test
    void getActivityById_unknownId_throwsActivityNotFound() {
        when(activityRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> activityService.getActivityById("missing"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Activity not found. id: missing");
    }
}

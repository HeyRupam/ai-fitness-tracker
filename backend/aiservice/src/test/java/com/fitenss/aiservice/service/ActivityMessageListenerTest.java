package com.fitenss.aiservice.service;

import com.fitenss.aiservice.model.Activity;
import com.fitenss.aiservice.model.Recomendation;
import com.fitenss.aiservice.repository.RecomondationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test for the RabbitMQ consumer. The listener method is invoked directly, so
 * no broker is needed; the AI service and the MongoDB repository are mocked.
 */
@ExtendWith(MockitoExtension.class)
class ActivityMessageListenerTest {

    @Mock
    private ActivityAIService activityAIService;

    @Mock
    private RecomondationRepository recomondationRepository;

    @InjectMocks
    private ActivityMessageListener listener;

    @Test
    void processActivity_incomingEvent_generatesRecommendationAndSavesIt() {
        Activity activity = new Activity();
        activity.setId("activity-1");
        activity.setUserId("kc-123");
        activity.setType("RUNNING");
        activity.setDuration(30);

        Recomendation generated = Recomendation.builder()
                .activityId("activity-1")
                .userId("kc-123")
                .recommendation("Nice run")
                .build();
        when(activityAIService.generateRecomendation(any(Activity.class))).thenReturn(generated);

        listener.processActivity(activity);

        verify(activityAIService).generateRecomendation(activity);
        verify(recomondationRepository).save(generated);
    }
}

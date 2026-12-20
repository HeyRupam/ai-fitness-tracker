package com.fitenss.aiservice.service;

import com.fitenss.aiservice.model.Recomendation;
import com.fitenss.aiservice.repository.RecomondationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RecomendationService}; the MongoDB repository is mocked.
 */
@ExtendWith(MockitoExtension.class)
class RecomendationServiceTest {

    @Mock
    private RecomondationRepository recomondationRepository;

    @InjectMocks
    private RecomendationService recomendationService;

    @Test
    void getActivityRecomendation_existingActivity_returnsRecommendation() {
        Recomendation stored = Recomendation.builder()
                .activityId("activity-1")
                .userId("kc-123")
                .recommendation("Nice run")
                .build();
        when(recomondationRepository.findByActivityId("activity-1")).thenReturn(Optional.of(stored));

        Recomendation found = recomendationService.getActivityRecomendation("activity-1");

        assertThat(found.getRecommendation()).isEqualTo("Nice run");
    }

    @Test
    void getActivityRecomendation_unknownActivityId_throwsNotFound() {
        when(recomondationRepository.findByActivityId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recomendationService.getActivityRecomendation("missing"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("No recomendation found for this activity: missing");
    }
}

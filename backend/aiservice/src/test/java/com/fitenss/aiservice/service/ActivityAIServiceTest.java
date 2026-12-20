package com.fitenss.aiservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fitenss.aiservice.model.Activity;
import com.fitenss.aiservice.model.Recomendation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ActivityAIService}. {@link GeminiService} is mocked, so no
 * HTTP call is made to the Google Gemini API.
 */
@ExtendWith(MockitoExtension.class)
class ActivityAIServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    private GeminiService geminiService;

    @InjectMocks
    private ActivityAIService activityAIService;

    private Activity activity;

    @BeforeEach
    void setUp() {
        activity = new Activity();
        activity.setId("activity-1");
        activity.setUserId("kc-123");
        activity.setType("RUNNING");
        activity.setDuration(30);
        activity.setCaloriesBurned(300);
        activity.setAdditionalMetrics(Map.of("distanceKm", 5.2));
    }

    /** Wraps {@code innerJson} the way the Gemini generateContent endpoint does. */
    private static String geminiEnvelope(String innerJson) {
        ObjectNode root = MAPPER.createObjectNode();
        ArrayNode candidates = root.putArray("candidates");
        ObjectNode candidate = candidates.addObject();
        ArrayNode parts = candidate.putObject("content").putArray("parts");
        parts.addObject().put("text", innerJson);
        return root.toString();
    }

    @Test
    void generateRecomendation_validGeminiResponse_mapsAnalysisAndLists() {
        String innerJson = """
                {
                  "analysis": {
                    "overall": "Solid 30 minute run.",
                    "pace": "Steady throughout.",
                    "heartRate": "Within your aerobic zone.",
                    "caloriesBurned": "On target for this duration."
                  },
                  "improvements": [
                    { "area": "Pace", "recommendation": "Add one interval session per week." }
                  ],
                  "suggestions": [
                    { "workout": "Tempo run", "description": "20 minutes at threshold pace." }
                  ],
                  "safety": ["Warm up for five minutes", "Stay hydrated"]
                }
                """;
        when(geminiService.getAnswer(anyString())).thenReturn(geminiEnvelope(innerJson));

        Recomendation recomendation = activityAIService.generateRecomendation(activity);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(geminiService).getAnswer(prompt.capture());
        assertThat(prompt.getValue()).contains("Activity Type: RUNNING", "Duration: 30");

        assertThat(recomendation.getActivityId()).isEqualTo("activity-1");
        assertThat(recomendation.getUserId()).isEqualTo("kc-123");
        assertThat(recomendation.getActivityType()).isEqualTo("RUNNING");
        assertThat(recomendation.getActivityDuration()).isEqualTo(30);
        assertThat(recomendation.getCaloriesBurned()).isEqualTo(300);
        assertThat(recomendation.getRecommendation())
                .contains("Solid 30 minute run.", "Steady throughout.", "Within your aerobic zone.");
        assertThat(recomendation.getImprovements())
                .containsExactly("Pace: Add one interval session per week.");
        assertThat(recomendation.getSuggestions())
                .containsExactly("Tempo run: 20 minutes at threshold pace.");
        assertThat(recomendation.getSafety())
                .containsExactly("Warm up for five minutes", "Stay hydrated");
    }

    @Test
    void generateRecomendation_whenGeminiClientThrows_returnsDefaultRecommendation() {
        when(geminiService.getAnswer(anyString())).thenThrow(new RuntimeException("gemini unreachable"));

        Recomendation recomendation = activityAIService.generateRecomendation(activity);

        assertThat(recomendation.getRecommendation()).isEqualTo("Unable to generate detailed analysis");
        assertThat(recomendation.getActivityId()).isEqualTo("activity-1");
        assertThat(recomendation.getSafety()).contains("Stay hydrated");
    }

    @Test
    void generateRecomendation_malformedGeminiResponse_returnsDefaultRecommendation() {
        when(geminiService.getAnswer(anyString())).thenReturn("<html>503 Service Unavailable</html>");

        Recomendation recomendation = activityAIService.generateRecomendation(activity);

        assertThat(recomendation.getRecommendation()).isEqualTo("Unable to generate detailed analysis");
        assertThat(recomendation.getImprovements()).containsExactly("Continue with your current routine");
    }
}

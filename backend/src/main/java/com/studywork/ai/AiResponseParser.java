package com.studywork.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.exception.BusinessRuleException;
import org.springframework.stereotype.Component;

/**
 * Parses Gemini JSON responses into structured objects (STEP 16).
 *
 * <p>Handles missing fields (defaults live in the DTOs), unexpected formats
 * and empty responses. Anything unparseable throws
 * {@link BusinessRuleException} (HTTP 422) with a safe message — never
 * echoing the raw completion (it may contain model output we do not want in
 * logs/responses).</p>
 */
@Component
public class AiResponseParser {

    private final ObjectMapper objectMapper;

    public AiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Parses a JSON document into {@code targetType}. */
    public <T> T parse(String json, Class<T> targetType) {
        requireNonEmpty(json);
        try {
            T value = objectMapper.readValue(json, targetType);
            if (value == null) {
                throw unparseable();
            }
            return value;
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            // Includes JsonProcessingException / mismatched shapes.
            throw unparseable();
        }
    }

    private void requireNonEmpty(String json) {
        if (json == null || json.isBlank()) {
            throw new BusinessRuleException(
                    "AI returned an empty response — please try again");
        }
    }

    private BusinessRuleException unparseable() {
        return new BusinessRuleException(
                "Could not understand the AI response — please try again");
    }
}

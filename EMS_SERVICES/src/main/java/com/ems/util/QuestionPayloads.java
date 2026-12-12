package com.ems.util;

import java.util.List;

import org.springframework.http.HttpStatus;

import com.ems.dto.response.ExamQuestionPayloadResponse;
import com.ems.entity.Question;
import com.ems.enums.QuestionType;
import com.ems.exception.BusinessException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * How a question is shown to a candidate while they sit a paper: its text,
 * type and options, and never its correct answers.
 *
 * <p>Shared by the real exam and the demo exam so the two cannot drift apart.
 * In particular, a change that started sending answers to one would have to be
 * made here, where it would reach both and be noticed.</p>
 */
public final class QuestionPayloads {

    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };

    private QuestionPayloads() {
    }

    public static ExamQuestionPayloadResponse toPayload(Question question, ObjectMapper objectMapper) {
        return new ExamQuestionPayloadResponse(
                question.getId(),
                question.getQuestionCode(),
                question.getQuestionText(),
                parseQuestionType(question.getQuestionType()),
                question.getSeverity(),
                readStringList(question.getOptionsJson(), objectMapper));
    }

    public static QuestionType parseQuestionType(String questionType) {
        return switch (questionType) {
            case "Single Choice", "SINGLE_CHOICE" -> QuestionType.SINGLE_CHOICE;
            case "Multiple Choice", "MULTIPLE_CHOICE" -> QuestionType.MULTIPLE_CHOICE;
            default -> throw new BusinessException("Unsupported question type: " + questionType,
                    HttpStatus.INTERNAL_SERVER_ERROR);
        };
    }

    public static List<String> readStringList(String rawJson, ObjectMapper objectMapper) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, STRING_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new BusinessException("Failed to load question payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}

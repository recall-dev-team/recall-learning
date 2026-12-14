package com.recall.meeting.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** 사유 목록 ↔ {@code agenda_item.snapshot_reasons}의 쉼표로 이은 문자열(예: {@code CONFIDENT_WRONG,SPLIT}). 사유가 없으면 빈 문자열입니다. */
@Converter
public class CandidateReasonsConverter implements AttributeConverter<List<CandidateReason>, String> {

    @Override
    public String convertToDatabaseColumn(List<CandidateReason> reasons) {
        return reasons.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public List<CandidateReason> convertToEntityAttribute(String value) {
        if (value == null || value.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(CandidateReason::valueOf).toList();
    }
}

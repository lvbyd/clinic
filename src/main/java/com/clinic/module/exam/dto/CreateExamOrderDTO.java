package com.clinic.module.exam.dto;
import jakarta.validation.constraints.NotEmpty; import java.util.List;
public record CreateExamOrderDTO(Long regId, Long recordId, @NotEmpty List<Long> itemIds) {}

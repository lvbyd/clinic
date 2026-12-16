package com.clinic.module.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record RecordExamBatchDTO(@NotEmpty(message = "请至少录入一个检查项目")
                                 @Valid List<RecordExamItemDTO> items) {
}

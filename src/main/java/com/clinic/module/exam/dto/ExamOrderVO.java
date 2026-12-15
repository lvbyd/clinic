package com.clinic.module.exam.dto;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.entity.ExamOrderItem;
import java.util.List;
public record ExamOrderVO(ExamOrder order, List<ExamOrderItem> items) {}

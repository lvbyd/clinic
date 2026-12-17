package com.clinic.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AiToolCatalog {
    private AiToolCatalog() {
    }

    public static List<Map<String, Object>> definitions() {
        return List.of(
                tool("get_my_exam_reports",
                        "查询当前就诊人的检查报告，包括结果、单位、参考范围、异常标记和结论。",
                        emptyParameters()),
                tool("get_my_prescriptions",
                        "查询当前就诊人的处方、诊断、医嘱、药品、数量和用法说明。",
                        emptyParameters()),
                tool("get_my_registrations",
                        "查询当前就诊人的挂号和就诊状态。",
                        emptyParameters()),
                tool("get_my_pending_charges",
                        "查询当前就诊人尚未缴纳的挂号费、处方费和检查费。",
                        emptyParameters()),
                tool("search_schedules",
                        "按科室名称和日期查询当前可挂号源，自动排除当天已经结束的时段。",
                        parameters(Map.of(
                                "departmentName", Map.of("type", "string",
                                        "description", "科室名称，可模糊匹配；不填表示全部科室"),
                                "date", Map.of("type", "string",
                                        "description", "就诊日期，格式 yyyy-MM-dd；不填表示今天")
                        ))),
                tool("get_departments",
                        "查询本诊所可挂号的科室列表。",
                        emptyParameters())
        );
    }

    public static String label(String toolName) {
        return switch (toolName == null ? "" : toolName) {
            case "get_my_exam_reports" -> "正在查询您的检查报告…";
            case "get_my_prescriptions" -> "正在查询您的处方和用药说明…";
            case "get_my_registrations" -> "正在查询您的挂号和就诊状态…";
            case "get_my_pending_charges" -> "正在查询您的待缴费用…";
            case "search_schedules" -> "正在查询可挂号源…";
            case "get_departments" -> "正在查询科室信息…";
            default -> "正在查询诊所信息…";
        };
    }

    private static Map<String, Object> emptyParameters() {
        return parameters(Map.of());
    }

    private static Map<String, Object> parameters(Map<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("additionalProperties", false);
        return schema;
    }

    private static Map<String, Object> tool(String name, String description,
                                            Map<String, Object> parameters) {
        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", name);
        function.put("description", description);
        function.put("parameters", parameters);
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("type", "function");
        tool.put("function", function);
        return tool;
    }
}

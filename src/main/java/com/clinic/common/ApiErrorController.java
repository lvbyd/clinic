package com.clinic.common;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 兜底处理未进入 ControllerAdvice 的容器级错误，保证响应体始终只有 code/msg/data。
 */
@RestController
public class ApiErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorController.class);

    @RequestMapping("/error")
    public ResponseEntity<Result<Void>> error(HttpServletRequest request, HttpServletResponse response) {
        int status = resolveStatus(request, response);
        HttpStatus httpStatus = HttpStatus.resolve(status);
        if (httpStatus == null) {
            httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;
        }

        Result<Void> body = switch (httpStatus) {
            case UNAUTHORIZED -> Result.fail(ErrorCode.UNAUTHORIZED);
            case FORBIDDEN -> Result.fail(ErrorCode.FORBIDDEN);
            case NOT_FOUND -> Result.fail(ErrorCode.NOT_FOUND, "请求的内容不存在或已被移除");
            default -> {
                if (httpStatus.is5xxServerError()) {
                    Object exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
                    log.error("container error traceId={}", traceId(), exception instanceof Throwable throwable ? throwable : null);
                    yield Result.fail(ErrorCode.INTERNAL_ERROR);
                }
                yield Result.fail(ErrorCode.PARAM_ERROR, "请求参数格式不正确");
            }
        };
        return ResponseEntity.status(httpStatus).body(body);
    }

    private int resolveStatus(HttpServletRequest request, HttpServletResponse response) {
        Object attribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (attribute instanceof Number number && number.intValue() >= 400) {
            return number.intValue();
        }
        return response.getStatus() >= 400 ? response.getStatus() : 500;
    }

    private String traceId() {
        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        return traceId == null || traceId.isBlank() ? "unavailable" : traceId;
    }
}

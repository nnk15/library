package com.library.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

public record ApiErrorResponse(ErrorDetail error) {

    public static ApiErrorResponse of(String code, String message, String requestId) {
        return new ApiErrorResponse(new ErrorDetail(code, message, null, requestId));
    }

    public static ApiErrorResponse of(String code, String message, Map<String, List<String>> fields, String requestId) {
        return new ApiErrorResponse(new ErrorDetail(code, message, fields, requestId));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ErrorDetail(
        String code,
        String message,
        Map<String, List<String>> fields,
        String requestId
    ) {
    }
}

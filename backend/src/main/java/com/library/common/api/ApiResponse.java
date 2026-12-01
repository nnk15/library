package com.library.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(T data, PaginationMeta pagination) {

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data, null);
    }

    public static <T> ApiResponse<T> of(T data, PaginationMeta pagination) {
        return new ApiResponse<>(data, pagination);
    }

    public record PaginationMeta(
        int page,
        int pageSize,
        long totalItems,
        int totalPages,
        boolean hasNextPage,
        boolean hasPreviousPage
    ) {
        public static PaginationMeta from(int page, int pageSize, long totalItems) {
            int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / pageSize);
            return new PaginationMeta(page, pageSize, totalItems, totalPages, page < totalPages, page > 1);
        }
    }
}

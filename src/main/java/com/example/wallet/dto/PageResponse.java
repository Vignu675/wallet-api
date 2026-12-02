package com.example.wallet.dto;

import java.util.List;

/** A stable, framework-independent page envelope (Spring's own Page JSON is not a supported contract). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
}

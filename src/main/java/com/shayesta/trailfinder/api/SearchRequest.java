package com.shayesta.trailfinder.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * @param asOf  treat this date as today. Optional; used by eval runs to make results reproducible.
 * @param limit how many ranked trails to return
 */
public record SearchRequest(
        @NotBlank(message = "query must not be blank")
        @Size(max = 500, message = "query must be 500 characters or fewer")
        String query,

        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate asOf,

        @Min(value = 1, message = "limit must be at least 1")
        @Max(value = 50, message = "limit must be 50 or fewer")
        Integer limit
) {
    public int limitOrDefault() {
        return limit == null ? 5 : limit;
    }
}

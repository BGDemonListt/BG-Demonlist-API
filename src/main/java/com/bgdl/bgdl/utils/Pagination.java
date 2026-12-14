package com.bgdl.bgdl.utils;

import com.bgdl.bgdl.exceptions.common.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class Pagination {
    private Pagination() {
    }

    public static PageRequest of(int page, int size, Sort sort) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BadRequestException("Page must be positive and size must be between 1 and 100.");
        }
        return PageRequest.of(page - 1, size, sort);
    }
}

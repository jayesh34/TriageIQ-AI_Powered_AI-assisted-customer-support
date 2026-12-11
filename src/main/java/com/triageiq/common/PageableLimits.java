package com.triageiq.common;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

public final class PageableLimits {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_PAGE_NUMBER = 1_000_000;

    private PageableLimits() {}

    public static Pageable validate(Pageable pageable) {
        if (pageable.getPageSize() > MAX_PAGE_SIZE
                || pageable.getPageNumber() > MAX_PAGE_NUMBER) {
            throw new TriageException(
                    HttpStatus.BAD_REQUEST,
                    "Pagination limit exceeded (maximum page size 100)",
                    "/problems/invalid-page");
        }
        return pageable;
    }
}

package com.bgdl.bgdl.models.response;

import java.util.List;
import java.util.function.Function;
import lombok.Builder;
import lombok.Data;
import org.springframework.data.domain.Page;

@Data
@Builder
public class PageResponse<T> {
    public static <E, T> PageResponse<T> from(Page<E> source, Function<E, T> mapper) {
        return PageResponse.<T>builder()
                .content(source.stream().map(mapper).toList())
                .page(source.getNumber() + 1)
                .size(source.getSize())
                .totalElements(source.getTotalElements())
                .totalPages(source.getTotalPages())
                .build();
    }

    private List<T> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}

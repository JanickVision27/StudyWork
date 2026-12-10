package com.studywork.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Pagination envelope for list endpoints (assumption documented: the spec
 * requires "pagination" but does not define the shape — content plus the
 * usual page metadata).
 */
public class PageResponse<T> {

    private List<T> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;

    public PageResponse() {
    }

    /** Maps a Spring Data {@link Page} into the API envelope data. */
    public static <E, T> PageResponse<T> from(Page<E> source, Function<E, T> mapper) {
        PageResponse<T> dto = new PageResponse<>();
        dto.content = source.getContent().stream().map(mapper).toList();
        dto.page = source.getNumber();
        dto.size = source.getSize();
        dto.totalElements = source.getTotalElements();
        dto.totalPages = source.getTotalPages();
        return dto;
    }

    public List<T> getContent() {
        return content;
    }

    public void setContent(List<T> content) {
        this.content = content;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public void setTotalElements(long totalElements) {
        this.totalElements = totalElements;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }
}

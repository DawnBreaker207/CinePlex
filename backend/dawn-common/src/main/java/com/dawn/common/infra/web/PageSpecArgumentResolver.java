package com.dawn.common.infra.web;

import org.springframework.core.MethodParameter;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.regex.Pattern;

/**
 * Resolves {@link PageSpec}-annotated {@link Pageable} parameters with strict bounds:
 * {@code page >= 0}, {@code 1 <= size <= min(spec.maxSize(), 100)}, and sanitized sort fields.
 */
public class PageSpecArgumentResolver implements HandlerMethodArgumentResolver {

    public static final int HARD_MAX_PAGE_SIZE = 100;
    private static final Pattern SAFE_SORT_FIELD = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_.]*$");

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(PageSpec.class)
                && Pageable.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter,
                                  ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest,
                                  WebDataBinderFactory binderFactory) {
        PageSpec spec = parameter.getParameterAnnotation(PageSpec.class);
        int maxAllowed = spec != null ? Math.min(spec.maxSize(), HARD_MAX_PAGE_SIZE) : HARD_MAX_PAGE_SIZE;
        int defaultSize = spec != null ? Math.min(Math.max(1, spec.defaultSize()), maxAllowed) : 20;

        int page = parseNonNegativeInt(webRequest.getParameter("page"), 0);
        int size = parseBoundedInt(webRequest.getParameter("size"), defaultSize, 1, maxAllowed);
        Sort sort = parseSort(webRequest.getParameter("sort"), spec);

        return PageRequest.of(page, size, sort);
    }

    private int parseNonNegativeInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private int parseBoundedInt(String raw, int fallback, int min, int max) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private Sort parseSort(String rawSort, PageSpec spec) {
        if (rawSort != null && !rawSort.isBlank()) {
            String[] parts = rawSort.split(",");
            String field = parts[0].trim();
            if (SAFE_SORT_FIELD.matcher(field).matches()) {
                Sort.Direction dir = (parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim()))
                        ? Sort.Direction.DESC
                        : Sort.Direction.ASC;
                return Sort.by(dir, field);
            }
        }
        if (spec != null && !spec.defaultSort().isBlank() && SAFE_SORT_FIELD.matcher(spec.defaultSort()).matches()) {
            return Sort.by(spec.descending() ? Sort.Direction.DESC : Sort.Direction.ASC, spec.defaultSort());
        }
        return Sort.unsorted();
    }
}

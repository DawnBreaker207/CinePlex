package com.dawn.common.infra.web;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class PageSpecArgumentResolverTest {

    private final PageSpecArgumentResolver resolver = new PageSpecArgumentResolver();

    @SuppressWarnings("unused")
    void sample(@PageSpec(defaultSize = 20, maxSize = 100, defaultSort = "createdAt", descending = true) Pageable pageable) {
    }

    private MethodParameter sampleParam() throws Exception {
        Method m = PageSpecArgumentResolverTest.class.getDeclaredMethod("sample", Pageable.class);
        return new MethodParameter(m, 0);
    }

    @Test
    void clampsNegativePageAndOutOfRangeSize() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setParameter("page", "-1");
        req.setParameter("size", "999");

        Pageable p = (Pageable) resolver.resolveArgument(sampleParam(), null, new ServletWebRequest(req), null);
        assertThat(p.getPageNumber()).isZero();
        assertThat(p.getPageSize()).isEqualTo(100);
    }

    @Test
    void clampsZeroSizeToMinimumOne() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setParameter("size", "0");

        Pageable p = (Pageable) resolver.resolveArgument(sampleParam(), null, new ServletWebRequest(req), null);
        assertThat(p.getPageSize()).isEqualTo(1);
    }

    @Test
    void rejectsUnsafeSortFieldAndFallsBackToDefault() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setParameter("sort", "id; DROP TABLE users,asc");

        Pageable p = (Pageable) resolver.resolveArgument(sampleParam(), null, new ServletWebRequest(req), null);
        assertThat(p.getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(p.getSort().getOrderFor("createdAt").isDescending()).isTrue();
    }
}

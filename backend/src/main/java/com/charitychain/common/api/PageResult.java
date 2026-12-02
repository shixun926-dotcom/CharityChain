package com.charitychain.common.api;

import com.charitychain.common.constant.CommonConstants;

import java.util.List;
import java.util.Objects;

/**
 * 分页响应体，结构见设计文档 7.2。
 *
 * <pre>
 * { "list": [], "page": 1, "size": 10, "total": 137, "pages": 14 }
 * </pre>
 *
 * <p>页码从 1 开始，{@code size} 上限 {@value CommonConstants#MAX_PAGE_SIZE}。
 * 这里的边界检查属于「最后一道防线」：正常请求应先经 Controller 的参数校验，
 * 能走到这里说明调用方传了非法值，属于编程错误。</p>
 *
 * @param <T> 列表元素类型
 */
public class PageResult<T> {

    private final List<T> list;

    private final int page;

    private final int size;

    private final long total;

    private final long pages;

    private PageResult(List<T> list, int page, int size, long total, long pages) {
        this.list = list;
        this.page = page;
        this.size = size;
        this.total = total;
        this.pages = pages;
    }

    /**
     * 构造分页结果。
     *
     * @param list  当前页数据，不可为 null
     * @param page  页码，从 1 开始
     * @param size  每页条数，1 ~ 100
     * @param total 总条数，不可为负
     */
    public static <T> PageResult<T> of(List<T> list, int page, int size, long total) {
        Objects.requireNonNull(list, "list 不能为空");
        if (page < 1) {
            throw new IllegalArgumentException("page 必须从 1 开始，实际为 " + page);
        }
        if (size < 1 || size > CommonConstants.MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在 1 ~ " + CommonConstants.MAX_PAGE_SIZE + " 之间，实际为 " + size);
        }
        if (total < 0) {
            throw new IllegalArgumentException("total 不能为负数，实际为 " + total);
        }
        long pages = (total + size - 1) / size;
        return new PageResult<>(List.copyOf(list), page, size, total, pages);
    }

    /** 空页，用于查询无结果时保持结构一致。 */
    public static <T> PageResult<T> empty(int page, int size) {
        return of(List.of(), page, size, 0L);
    }

    public List<T> getList() {
        return list;
    }

    public int getPage() {
        return page;
    }

    public int getSize() {
        return size;
    }

    public long getTotal() {
        return total;
    }

    public long getPages() {
        return pages;
    }
}

package com.charitychain.common.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 分页结构测试。页数计算是前端分页器直接依赖的值，必须钉死。
 */
class PageResultTest {

    @Test
    @DisplayName("总页数向上取整")
    void calculatesPages() {
        PageResult<String> result = PageResult.of(List.of("a", "b"), 2, 10, 137);

        assertThat(result.getPages()).isEqualTo(14);
        assertThat(result.getTotal()).isEqualTo(137);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("整除时不额外加一页")
    void noExtraPageWhenExactDivision() {
        assertThat(PageResult.of(List.of(), 1, 10, 30).getPages()).isEqualTo(3);
    }

    @Test
    @DisplayName("空页结构与普通页一致")
    void emptyPageKeepsShape() {
        PageResult<String> empty = PageResult.empty(1, 10);

        assertThat(empty.getList()).isEmpty();
        assertThat(empty.getTotal()).isZero();
        assertThat(empty.getPages()).isZero();
    }

    @Test
    @DisplayName("非法分页参数直接失败（最后一道防线）")
    void rejectsInvalidArguments() {
        assertThatThrownBy(() -> PageResult.of(List.of(), 0, 10, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("page");
        assertThatThrownBy(() -> PageResult.of(List.of(), 1, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("size");
        assertThatThrownBy(() -> PageResult.of(List.of(), 1, 101, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("size");
        assertThatThrownBy(() -> PageResult.of(List.of(), 1, 10, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("total");
    }

    @Test
    @DisplayName("列表做防御性拷贝，外部修改不影响结果")
    void copiesListDefensively() {
        List<String> source = new java.util.ArrayList<>(List.of("a"));
        PageResult<String> result = PageResult.of(source, 1, 10, 1);
        source.add("b");

        assertThat(result.getList()).containsExactly("a");
    }
}

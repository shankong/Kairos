package com.kairos.common.result;

import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * <p>
 *      分页查询响应
 *      list 当前页数据，total 总条数，page 当前页码，size 每页条数
 * </p>
 *
 * @param <T> 列表元素类型
 * @author shankong
 * @since 2026-12-09
 */
@Data
@Builder
public class PageResult<T> {

    private List<T> list;
    private long total;
    private long page;
    private long size;

    /**
     * 构造分页结果，list 为 null 时归一化为空列表
     *
     * @param list  当前页数据
     * @param total 总条数
     * @param page  当前页码
     * @param size  每页条数
     * @return PageResult<T> 分页结果
     */
    public static <T> PageResult<T> of(List<T> list, long total, long page, long size) {
        return PageResult.<T>builder()
                .list(list == null ? List.of() : list)
                .total(total)
                .page(page)
                .size(size)
                .build();
    }
}

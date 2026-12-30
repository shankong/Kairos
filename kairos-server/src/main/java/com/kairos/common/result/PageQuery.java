package com.kairos.common.result;

import lombok.Data;

/**
 * <p>
 *      分页查询请求参数
 *      page 默认 1，size 默认 10，最大 100
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
@Data
public class PageQuery {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 100;

    private Integer page = DEFAULT_PAGE;
    private Integer size = DEFAULT_SIZE;

    public void setPage(Integer page) {
        this.page = (page == null || page < 1) ? DEFAULT_PAGE : page;
    }

    public void setSize(Integer size) {
        if (size == null || size < 1) {
            this.size = DEFAULT_SIZE;
        } else {
            this.size = Math.min(size, MAX_SIZE);
        }
    }
}

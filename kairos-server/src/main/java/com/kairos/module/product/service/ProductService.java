package com.kairos.module.product.service;

import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.module.product.dto.ProductSaveRequest;
import com.kairos.module.product.vo.ProductVO;

/**
 * <p>
 *      商品管理服务
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
public interface ProductService {
    /**
     * 分页查询商品
     *
     * @param query   分页参数（page、size）
     * @param keyword 可选搜索关键字，匹配商品名称或副标题；为空时不过滤
     * @return 当前页商品列表及总条数
     */
    PageResult<ProductVO> page(PageQuery query, String keyword);

    /**
     * 创建商品
     *
     * @param request 要创建的商品请求体
     * @return 创建的商品 id
     */
    Long create(ProductSaveRequest request);

    /**
     * 修改商品
     *
     * @param id 要修改的商品 id
     * @param request 修改的参数请求体
     */
    void update(Long id, ProductSaveRequest request);

    /**
     * 删除商品
     *
     * @param id 要删除的商品的 id
     */
    void delete(Long id);
}

package com.kairos.module.product.controller;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.common.result.Result;
import com.kairos.module.product.dto.ProductSaveRequest;
import com.kairos.module.product.service.ProductService;
import com.kairos.module.product.vo.ProductVO;


/**
 * <p>
 *      管理端商品接口
 *      提供商品的增删改查，需要管理员权限
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    @Resource
    private ProductService productService;

    /**
     * 商品分页列表
     *
     * @param query   分页查询请求参数（page、size 从查询串绑定到 PageQuery）
     * @param keyword 条件查询字符，可选
     * @return 当前页数据，total 总条数，page 当前页码，size 每页条数
     */
    @GetMapping
    public Result<PageResult<ProductVO>> page(PageQuery query, @RequestParam(required = false) String keyword) {
        PageResult<ProductVO> result = productService.page(query, keyword);
        return Result.ok(result);
    }

    /**
     * 创建商品
     *
     * @param request 新增商品请求体（JSON）
     * @return 新建商品的 id
     */
    @PostMapping
    public Result<Long> create(@Valid @RequestBody ProductSaveRequest request) {
        Long id = productService.create(request);
        return Result.ok(id);
    }

    /**
     * 更改商品
     *
     * @param id 要更改商品的 id
     * @param request 更改的内容请求体
     * @return 统一的 Result
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ProductSaveRequest request) {
        productService.update(id, request);
        return Result.ok();
    }

    /**
     * 删除商品
     *
     * @param id 要删除商品的 id
     * @return 统一的 Result
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id){
        productService.delete(id);
        return Result.ok();
    }
}

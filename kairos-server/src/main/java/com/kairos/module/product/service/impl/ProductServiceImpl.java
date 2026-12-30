package com.kairos.module.product.service.impl;

import java.util.List;

import jakarta.annotation.Resource;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.common.result.ResultCode;
import com.kairos.module.product.dto.ProductSaveRequest;
import com.kairos.module.product.entity.Product;
import com.kairos.module.product.mapper.ProductMapper;
import com.kairos.module.product.service.ProductService;
import com.kairos.module.product.vo.ProductVO;

/**
 * <p>
 * 商品管理服务实现
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
@Slf4j
@Service
public class ProductServiceImpl implements ProductService {

    @Resource
    private ProductMapper productMapper;

    @Override
    public PageResult<ProductVO> page(PageQuery query, String keyword) {
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        // 查询添加关键字(如果有)
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Product::getName, keyword)
                    .or()
                    .like(Product::getSubtitle, keyword));
        }
        wrapper.orderByDesc(Product::getId);
        // 创建分页查询工具
        Page<Product> page = new Page<>(query.getPage(), query.getSize());

        IPage<Product> result = productMapper.selectPage(page, wrapper);

        List<ProductVO> list = result.getRecords().stream()
                .map(ProductVO::from)
                .toList();

        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    /**
     * 创建商品，status 为空时默认 1（上架）
     *
     * @param request 商品请求体
     * @return Long 新建商品的 id
     */
    @Override
    public Long create(ProductSaveRequest request) {
        Product product = toEntity(request);
        if (product.getStatus() == null) {
            product.setStatus(1);
        }
        int rows;
        try {
            rows = productMapper.insert(product);
        } catch (RuntimeException e) {
            log.error("添加商品失败，operatorId={}", UserContext.getUserId(), e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        if (rows != 1) {
            log.error("添加商品失败，operatorId={}, rows={}", UserContext.getUserId(), rows);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("添加商品成功，operatorId={}, productId={}", UserContext.getUserId(), product.getId());
        return product.getId();
    }

    /**
     * 修改商品，商品不存在时抛 PRODUCT_NOT_FOUND
     *
     * @param id      商品 id
     * @param request 修改参数
     */
    @Override
    public void update(Long id, ProductSaveRequest request) {
        if (productMapper.selectById(id) == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }
        Product product = toEntity(request);
        product.setId(id);
        int rows;
        try {
            rows = productMapper.updateById(product);
        } catch (RuntimeException e) {
            log.error("更改商品失败，operatorId={}, productId={}", UserContext.getUserId(), id, e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        if (rows != 1) {
            log.error("更改商品失败，operatorId={}, productId={}, rows={}", UserContext.getUserId(), id, rows);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("更改商品成功，operatorId={}, productId={}", UserContext.getUserId(), id);
    }

    /**
     * 删除商品，商品不存在时抛 PRODUCT_NOT_FOUND
     *
     * @param id 商品 id
     */
    @Override
    public void delete(Long id) {
        Product product = productMapper.selectById(id);
        if (product == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }
        int rows;
        try {
            rows = productMapper.deleteById(id);
        } catch (RuntimeException e) {
            log.error("删除商品失败，operatorId={}, productId={}", UserContext.getUserId(), id, e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        if (rows != 1) {
            log.error("删除商品失败，operatorId={}, productId={}, rows={}", UserContext.getUserId(), id, rows);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("删除商品成功，operatorId={}, productId={}", UserContext.getUserId(), id);

    }

    /**
     * 请求体转实体，字段一一映射
     *
     * @param request 商品请求体
     * @return Product 商品实体
     */
    private Product toEntity(ProductSaveRequest request) {
        Product product = new Product();
        product.setName(request.getName());
        product.setSubtitle(request.getSubtitle());
        product.setImageUrl(request.getImageUrl());
        product.setDescription(request.getDescription());
        product.setOriginalPrice(request.getOriginalPrice());
        product.setAvailableStock(request.getAvailableStock());
        product.setStatus(request.getStatus());
        return product;
    }
}

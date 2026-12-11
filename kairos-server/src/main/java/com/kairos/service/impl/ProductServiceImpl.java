package com.kairos.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kairos.common.BusinessException;
import com.kairos.common.PageResult;
import com.kairos.common.ResultCode;
import com.kairos.dto.PageQuery;
import com.kairos.dto.ProductSaveRequest;
import com.kairos.dto.ProductVO;
import com.kairos.entity.Product;
import com.kairos.mapper.ProductMapper;
import com.kairos.service.ProductService;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/**
 * <p>
 *      商品管理服务实现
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
        try {
            productMapper.insert(product);
        } catch (Exception e) {
            // 记录失败原因（含完整堆栈），对外统一抛系统异常，不向用户暴露内部细节
            log.error("添加商品失败，name={}, subtitle={}", product.getName(), product.getSubtitle(), e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("添加商品成功，id={}, name={}", product.getId(), product.getName());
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
        try {
            productMapper.updateById(product);
        } catch (Exception e) {
            // 记录失败原因（含完整堆栈），对外统一抛系统异常，不向用户暴露内部细节
            log.error("更改商品失败，name={}, subtitle={}", product.getName(), product.getSubtitle(), e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("更改商品成功，id={}, name={}", product.getId(), product.getName());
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
        try {
            productMapper.deleteById(id);
        } catch (Exception e) {
            // 记录失败原因（含完整堆栈），对外统一抛系统异常，不向用户暴露内部细节
            log.error("删除商品失败，name={}, subtitle={}", product.getName(), product.getSubtitle(), e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("删除商品成功，id={}, name={}", product.getId(), product.getName());
        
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
        product.setStatus(request.getStatus());
        return product;
    }
}

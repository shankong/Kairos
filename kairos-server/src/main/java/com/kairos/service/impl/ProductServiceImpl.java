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

/**
 * <p>
 *      商品管理服务实现
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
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

    @Override
    public Long create(ProductSaveRequest request) {
        Product product = toEntity(request);
        if (product.getStatus() == null) {
            product.setStatus(1);
        }
        productMapper.insert(product);
        return product.getId();
    }

    @Override
    public void update(Long id, ProductSaveRequest request) {
        if (productMapper.selectById(id) == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }
        Product product = toEntity(request);
        product.setId(id);
        productMapper.updateById(product);
    }

    @Override
    public void delete(Long id) {
        if (productMapper.selectById(id) == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }
        productMapper.deleteById(id);
    }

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

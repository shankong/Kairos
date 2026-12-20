package com.kairos.service.impl;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kairos.common.BusinessException;
import com.kairos.common.PageResult;
import com.kairos.common.ResultCode;
import com.kairos.context.UserContext;
import com.kairos.dto.ActivitySaveRequest;
import com.kairos.dto.ActivityVO;
import com.kairos.dto.PageQuery;
import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;
import com.kairos.mapper.ProductMapper;
import com.kairos.mapper.SeckillActivityMapper;
import com.kairos.service.ActivityService;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ActivityServiceImpl implements ActivityService {
    @Resource
    private SeckillActivityMapper seckillActivityMapper;
    @Resource
    private ProductMapper productMapper;

    @Override
    public PageResult<ActivityVO> page(PageQuery query, Long productId, Integer status) {
        // 1. 构建查询条件
        LambdaQueryWrapper<SeckillActivity> wrapper = new LambdaQueryWrapper<>();
        
        wrapper
            .eq(productId != null, SeckillActivity::getProductId, productId)
            .eq(status != null, SeckillActivity::getStatus, status)
            .orderByDesc(SeckillActivity::getId);
        
        // 2. 分页查询活动
        Page<SeckillActivity> page = new Page<>(query.getPage(), query.getSize());
        IPage<SeckillActivity> result = seckillActivityMapper.selectPage(page, wrapper);
        List<SeckillActivity> activities = result.getRecords();

        // 3. 当前页没有数据，直接返回空列表
        if(activities.isEmpty()){
            return PageResult.of(
                List.of(),
                result.getTotal(),
                result.getCurrent(),
                result.getSize()
            );
        }

        // 4. 提取商品并去重
        List<Long> productIds = activities.stream()
                .map(SeckillActivity::getProductId)
                .distinct()     // 去重
                .toList(); 

        // 5. 批量查询相关商品
        List<Product> products = productMapper.selectByIds(productIds);

        // 6. 构建商品 Id 与商品对象得映射
        Map<Long, Product> productMap = products.stream()
            // Collectors.toMap: 将 Stream 中的元素收集成 Map
            .collect(Collectors.toMap(
                    product -> product.getId(),
                    product -> product
            ));
        
        //7. 将活动和商品组装成 ActivityVO
        List<ActivityVO> list = activities.stream()
            .map(activity -> {
                Product product = productMap.get(activity.getProductId());
                return ActivityVO.from(activity, product);
            })
            .toList();

        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Override
    public Long create(ActivitySaveRequest req) {
        // 1. 查询参数是否合法
        req.validateBusinessRules();

        // 2. 查询相关商品
        Product product = productMapper.selectById(req.getProductId());

        // 3. 判断商品是否存在
        if(product == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }

        // 4. 创建活动实体对象
        SeckillActivity activity = toNewEntity(req);

        // 5. 插入数据库
        int rows;
        try {
            rows = seckillActivityMapper.insert(activity);
        } catch (RuntimeException e) {
            log.error("创建秒杀活动失败，operatorId={}, productId={}",
                    UserContext.getUserId(), activity.getProductId(), e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        if (rows != 1) {
            log.error("创建秒杀活动失败，operatorId={}, productId={}, rows={}",
                    UserContext.getUserId(), activity.getProductId(), rows);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }

        log.info("创建秒杀活动成功，operatorId={}, activityId={}, productId={}, stock={}",
                UserContext.getUserId(),
                activity.getId(),
                activity.getProductId(),
                activity.getStock());

        return activity.getId();
    }

    /**
     * 请求体转活动实体，服务端默认初始化初始库存和草稿状态
     *
     * @param req 活动请求体
     * @return SeckillActivity 活动实体
     */
    private SeckillActivity toNewEntity(ActivitySaveRequest req) {
        SeckillActivity activity = new SeckillActivity();
        activity.setProductId(req.getProductId());
        activity.setSeckillPrice(req.getSeckillPrice());
        activity.setStock(req.getStock());
        activity.setInitialStock(req.getStock());
        activity.setStartTime(req.getStartTime());
        activity.setEndTime(req.getEndTime());
        activity.setStatus(0);
        return activity;
    }
    
}

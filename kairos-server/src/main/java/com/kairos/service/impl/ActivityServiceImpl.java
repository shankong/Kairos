package com.kairos.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import com.kairos.service.ActivityCacheService;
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
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    private ActivityCacheService activityCacheService;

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
        if (activities.isEmpty()) {
            return PageResult.of(
                    List.of(),
                    result.getTotal(),
                    result.getCurrent(),
                    result.getSize());
        }

        // 4. 提取商品并去重
        List<Long> productIds = activities.stream()
                .map(SeckillActivity::getProductId)
                .distinct() // 去重
                .toList();

        // 5. 批量查询相关商品
        List<Product> products = productMapper.selectByIds(productIds);

        // 6. 构建商品 Id 与商品对象得映射
        Map<Long, Product> productMap = products.stream()
                // Collectors.toMap: 将 Stream 中的元素收集成 Map
                .collect(Collectors.toMap(
                        product -> product.getId(),
                        product -> product));

        // 7. 将活动和商品组装成 ActivityVO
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
        if (product == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }

        // 4. 创建活动实体对象
        SeckillActivity activity = toEntity(req, null);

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

    @Override
    public void update(Long id, ActivitySaveRequest req) {
        // 1. 查询参数是否合法
        req.validateBusinessRules();

        // 2. 查询活动并怕判断是否存在或为草稿
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if (activity == null) {
            throw new BusinessException(ResultCode.ACTIVITY_NOT_FOUND);
        } else if (activity.getStatus() != 0) {
            throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
        }

        // 3. 查询请求商品是否存在
        Product product = productMapper.selectById(req.getProductId());
        if (product == null) {
            throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
        }

        // 4. 构建更新实体
        SeckillActivity updateActivity = toEntity(req, id);

        // 5. 更新数据库
        LambdaUpdateWrapper<SeckillActivity> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(SeckillActivity::getId, id)
                .eq(SeckillActivity::getStatus, 0);
        int rows;
        try {
            rows = seckillActivityMapper.update(updateActivity, wrapper);
        } catch (RuntimeException e) {
            log.error("更改秒杀活动失败，operatorId={}, activityId={}, oldProductId={}, newProductId={}",
                    UserContext.getUserId(),
                    id,
                    activity.getProductId(),
                    req.getProductId(),
                    e);
            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        if (rows != 1) {
            SeckillActivity latestActivity = seckillActivityMapper.selectById(id);

            if (latestActivity == null) {
                throw new BusinessException(ResultCode.ACTIVITY_NOT_FOUND);
            }

            if (latestActivity.getStatus() != 0) {
                throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
            }

            Product latestProduct = productMapper.selectById(req.getProductId());

            if (latestProduct == null) {
                throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
            }

            // 无法确定失败原因，兜底处理
            log.error("更改秒杀活动失败，operatorId={}, activityId={}, productId={}, rows={}",
                    UserContext.getUserId(), id, req.getProductId(), rows);

            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        }
        log.info("更改秒杀活动成功，operatorId={}, activityId={}, productId={}, stock={}",
                UserContext.getUserId(),
                updateActivity.getId(),
                updateActivity.getProductId(),
                updateActivity.getStock());
    }

    @Override
    public void publish(Long activityId) {
        // 命名 Redis 锁
        String lockKey = "lockKey:activity:" + activityId;
        // 建立 Redis 锁
        RLock lock = redissonClient.getLock(lockKey);

        String publishBatch = UUID.randomUUID().toString();

        try {
            // 尝试获取 Redis 锁
            boolean locked = lock.tryLock(0, TimeUnit.SECONDS);
            if (!locked)
                throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
            // 开启数据库事务
            transactionTemplate.executeWithoutResult(status -> {
                // 查询活动并怕判断是否存在或为草稿
                SeckillActivity activity = seckillActivityMapper.selectById(activityId);
                if (activity == null) {
                    throw new BusinessException(ResultCode.ACTIVITY_NOT_FOUND);
                }
                if (activity.getStatus() != 0) {
                    log.warn("发布秒杀活动失败，原因=活动非草稿状态，operatorId={}, activityId={}, status={}",
                            UserContext.getUserId(),
                            activityId,
                            activity.getStatus());

                    throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
                }

                // 校验活动业务规则
                LocalDateTime now = LocalDateTime.now();
                if (!activity.getEndTime().isAfter(activity.getStartTime())) {
                    throw new BusinessException(
                            ResultCode.ACTIVITY_TIME_INVALID);
                }
                if (!activity.getEndTime().isAfter(now)) {
                    log.warn("发布秒杀活动失败，原因=活动已过期，activityId={}, endTime={}, now={}",
                            activityId,
                            activity.getEndTime(),
                            now);

                    throw new BusinessException(ResultCode.ACTIVITY_TIME_INVALID);
                }
                Integer stock = activity.getStock();
                if (stock == null || stock < 1) {
                    throw new BusinessException(ResultCode.ACTIVITY_STOCK_INVALID);
                }

                // 查询关联商品，并判断商品属性
                Product product = productMapper.selectById(activity.getProductId());
                if (product == null) {
                    throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
                }
                if (product.getStatus() == 0) {
                    throw new BusinessException(ResultCode.PRODUCT_OFFLINE);
                }
                if (product.getAvailableStock() < activity.getStock()) {
                    log.warn(
                            "发布秒杀活动失败，原因=商品可用库存不足，operatorId={}, activityId={}, productId={}, availableStock={}, activityStock={}",
                            UserContext.getUserId(),
                            activityId,
                            product.getId(),
                            product.getAvailableStock(),
                            activity.getStock());

                    throw new BusinessException(ResultCode.PRODUCT_STOCK_NOT_ENOUGH);
                }

                // 预占商品库存
                LambdaUpdateWrapper<Product> stockWrapper = new LambdaUpdateWrapper<>();
                stockWrapper
                        .eq(Product::getId, activity.getProductId())
                        .eq(Product::getStatus, 1)
                        .ge(Product::getAvailableStock, activity.getStock())
                        .setDecrBy(Product::getAvailableStock, activity.getStock());
                int stockRows = productMapper.update(null, stockWrapper);
                if (stockRows != 1) {
                    log.warn("商品库存预占失败，activityId={}, productId={}, requestedStock={}",
                            activityId, activity.getProductId(), activity.getStock());

                    throw new BusinessException(ResultCode.ACTIVITY_STOCK_INVALID);
                }

                // 条件更新活动状态
                LambdaUpdateWrapper<SeckillActivity> activityWrapper = new LambdaUpdateWrapper<>();
                activityWrapper
                        .eq(SeckillActivity::getId, activityId)
                        .eq(SeckillActivity::getStatus, 0)
                        .set(SeckillActivity::getStatus, 1);
                int statusRows = seckillActivityMapper.update(null, activityWrapper);
                if (statusRows != 1) {
                    throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
                }

                // 活动预热
                activityCacheService.preheat(activity, product, publishBatch);
            });

            boolean enabled = activityCacheService.setEnabled(activityId, publishBatch);

            if (!enabled) {
                throw new RuntimeException();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            log.error("发布秒杀活动失败，原因=获取分布式锁时线程被中断，operatorId={}, activityId={}",
                    UserContext.getUserId(), activityId, e);

            throw new BusinessException(ResultCode.SYSTEM_ERROR);

        } catch (BusinessException e) {
            // 保留原有业务异常
            throw e;

        } catch (RuntimeException e) {
            log.error("发布秒杀活动失败，operatorId={}, activityId={}, exceptionType={}, reason={}",
                    UserContext.getUserId(),
                    activityId,
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e);

            if (activityCacheService.getPublishBatch(activityId).equals(publishBatch)) {
                activityCacheService.clear(activityId);
            }

            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 请求体转活动实体，服务端默认初始化初始库存和草稿状态
     *
     * @param req 活动请求体
     * @return SeckillActivity 活动实体
     */
    private SeckillActivity toEntity(ActivitySaveRequest req, Long id) {
        SeckillActivity activity = new SeckillActivity();
        if (id != null) {
            activity.setId(id);
        }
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

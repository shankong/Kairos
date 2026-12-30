package com.kairos.module.activity.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import jakarta.annotation.Resource;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.common.result.ResultCode;
import com.kairos.module.activity.dto.ActivitySaveRequest;
import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.activity.mapper.SeckillActivityMapper;
import com.kairos.module.activity.service.ActivityCacheService;
import com.kairos.module.activity.service.ActivityService;
import com.kairos.module.activity.vo.ActivityVO;
import com.kairos.module.product.entity.Product;
import com.kairos.module.product.mapper.ProductMapper;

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

        // 4. 提取当前页的商品 ID 并去重
        List<Long> productIds = activities.stream()
                .map(SeckillActivity::getProductId)
                .distinct() // 去重
                .toList();

        // 5. 批量查询相关商品
        List<Product> products = productMapper.selectByIds(productIds);

        // 6. 构建商品 ID 与商品对象的映射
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

        // 2. 判断活动是否存在且处于草稿状态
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

        // 5. 更新时再次判断草稿状态，防止覆盖刚发布的活动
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
        // 1. 发布和下架共用同一把活动锁
        String lockKey = "lockKey:activity:" + activityId;
        // 建立 Redis 锁
        RLock lock = redissonClient.getLock(lockKey);

        // 2. 每次发布生成一个批次号，预热、启用和异常清理时使用同一个批次号
        String publishBatch = UUID.randomUUID().toString();

        boolean committed = false;

        try {
            // 3. 尝试获取锁，已有其他请求操作该活动时直接返回失败
            boolean locked = lock.tryLock(0, TimeUnit.SECONDS);
            if (!locked)
                throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
            // 4. 商品库存预占和活动状态修改放在同一个事务中
            transactionTemplate.executeWithoutResult(status -> {
                // 锁定活动记录，判断活动是否存在且处于草稿状态
                SeckillActivity activity = selectActivityForUpdate(activityId);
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

                // 不同活动可能同时使用同一商品，扣减时再次判断上架状态和可用库存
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

                    throw new BusinessException(ResultCode.PRODUCT_STOCK_NOT_ENOUGH);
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

                // 先写入未启用的缓存，预热抛出异常时回滚数据库事务
                activityCacheService.preheat(activity, product, publishBatch);
            });

            // 5. 数据库已提交，后续只重试启用缓存，不能再次扣减商品库存
            committed = true;

            boolean enabled = enableWithRetry(activityId, publishBatch);

            if (!enabled) {
                log.error("数据库已提交，但活动缓存启用失败，activityId={}, publishBatch={}",
                        activityId, publishBatch);

                throw new BusinessException(ResultCode.SYSTEM_ERROR);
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

            // MySQL 回滚不会撤销 Redis 写入，清理前先核对本次发布的批次号
            if (!committed) {
                try {
                    // 清理本次发布产生的缓存
                    activityCacheService.clearIfBatchMatches(
                            activityId, publishBatch);

                } catch (Exception ex) {
                    // 记录缓存清理异常，避免影响原有异常处理
                    log.error("活动发布失败后清理缓存异常，activityId={}, publishBatch={}",
                            activityId, publishBatch, ex);
                }
            }

            throw new BusinessException(ResultCode.SYSTEM_ERROR);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void offline(Long activityId) {
        // 1. 按活动 ID 获取与发布时相同的分布式锁
        String lockKey = "lockKey:activity:" + activityId;
        // 建立 Redis 锁
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // 尝试获取锁
            boolean locked = lock.tryLock(0, TimeUnit.SECONDS);
            if (!locked)
                throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);

            // 2. 在同一个事务中归还商品库存并修改活动状态
            transactionTemplate.executeWithoutResult(status -> {

                // 锁定活动记录后再读取余量，防止结算期间其他事务修改活动库存
                SeckillActivity activity = selectActivityForUpdate(activityId);
                if (activity == null) {
                    throw new BusinessException(ResultCode.ACTIVITY_NOT_FOUND);
                }
                if (activity.getStatus() != 1) {
                    log.warn("下架秒杀活动失败，原因=活动非发布状态，operatorId={}, activityId={}, status={}",
                            UserContext.getUserId(),
                            activityId,
                            activity.getStatus());

                    throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
                }

                // 查询商品是否存在
                Product product = productMapper.selectById(activity.getProductId());
                if (product == null) {
                    throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
                }

                // 只归还数据库中的活动剩余库存，已售罄时跳过商品库存更新
                if (activity.getStock() != null && activity.getStock() > 0) {
                    LambdaUpdateWrapper<Product> stockWrapper = new LambdaUpdateWrapper<>();
                    stockWrapper
                            .eq(Product::getId, activity.getProductId())
                            .setIncrBy(Product::getAvailableStock, activity.getStock());
                    int stockRows = productMapper.update(null, stockWrapper);
                    if (stockRows != 1) {
                        throw new BusinessException(ResultCode.PRODUCT_NOT_FOUND);
                    }
                }

                // 将已发布（1）改为已下架（3），清零剩余库存，保留初始库存
                LambdaUpdateWrapper<SeckillActivity> activityWrapper = new LambdaUpdateWrapper<>();
                activityWrapper
                        .eq(SeckillActivity::getId, activityId)
                        .eq(SeckillActivity::getStatus, 1)
                        .set(SeckillActivity::getStatus, 3)
                        .set(SeckillActivity::getStock, 0);
                int statusRows = seckillActivityMapper.update(null, activityWrapper);
                if (statusRows != 1) {
                    throw new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID);
                }

            });

            // 3. 事务提交后再清理 Redis，清理失败时只重试删除缓存
            boolean cleared = redisClear(activityId);
            if (!cleared) {
                log.error("数据库已提交，但活动缓存清理失败，activityId={}",
                        activityId);

                throw new BusinessException(ResultCode.SYSTEM_ERROR);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            log.error("下架秒杀活动失败，原因=获取分布式锁时线程被中断，operatorId={}, activityId={}",
                    UserContext.getUserId(), activityId, e);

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
     * @param id  活动 ID，创建草稿时传 null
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

    // 必须在事务内调用，行锁一直持有到提交或回滚。
    private SeckillActivity selectActivityForUpdate(Long activityId) {
        return seckillActivityMapper.selectOne(new LambdaQueryWrapper<SeckillActivity>()
                .eq(SeckillActivity::getId, activityId)
                .last("FOR UPDATE"));
    }

    /**
     * 启用活动缓存，数据访问异常时最多尝试 3 次
     *
     * @param activityId   活动 ID
     * @param publishBatch 本次发布的批次号
     * @return 启用成功返回 true，批次不匹配、重试耗尽或等待中断时返回 false
     */
    private boolean enableWithRetry(Long activityId, String publishBatch) {

        // 最多调用三次
        for (int i = 1; i <= 3; i++) {
            try {

                // 调用 setEnabled
                boolean enabled = activityCacheService
                        .setEnabled(activityId, publishBatch);

                // 成功直接返回 true
                if (enabled) {
                    return true;
                }

                // 批次不匹配或缓存不存在
                return false;

            } catch (DataAccessException e) {
                log.warn("缓存启用失败，activityId={}，第{}次尝试",
                        activityId, i, e);

                if (i < 3) {
                    try {

                        // 等 200ms 重试
                        Thread.sleep(200);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            }
        }

        // 三次均失败返回 false
        return false;
    }

    private void clearIfBatchMatchesWithRetry(Long activityId, String publishBatch) {
        // 最多调用三次
        for (int i = 1; i <= 3; i++) {
            try {

                // 调用 clearIfBatchMatches
                activityCacheService.clearIfBatchMatches(activityId, publishBatch);

                // 删除成功、批次不匹配或缓存不存在，均无需重试
                return;

            } catch (RedisConnectionFailureException | QueryTimeoutException e) {
                if (i < 3) {
                    try {
                        log.warn("缓存清理失败，activityId={}，第{}次尝试",
                        activityId, i, e);

                        // 等 200ms 重试
                        Thread.sleep(200);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                } else {
                    log.error("缓存清理失败，activityId={}，publishBatch={}", activityId, publishBatch, e);
                    return;
                }

            } catch (DataAccessException e) {
                log.error("缓存清理失败，activityId={}，publishBatch={}", activityId, publishBatch, e);
                return;
            }
        }
    }

    /**
     * 清理活动缓存，数据访问异常时最多尝试 3 次
     *
     * @param activityId 活动 ID
     * @return 清理成功返回 true，重试耗尽或等待中断时返回 false
     */
    private boolean redisClear(Long activityId) {

        // 最多调用三次
        for (int i = 1; i <= 3; i++) {
            try {
                activityCacheService.clear(activityId);
                return true;
            } catch (DataAccessException e) {
                log.warn("缓存清除失败，activityId={}，第{}次尝试",
                        activityId, i, e);

                if (i < 3) {
                    try {

                        // 等 200ms 重试
                        Thread.sleep(200);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            }
        }

        // 三次均失败返回 false
        return false;
    }

}

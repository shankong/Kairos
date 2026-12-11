package com.kairos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.kairos.common.BusinessException;
import com.kairos.common.PageResult;
import com.kairos.common.ResultCode;
import com.kairos.dto.PageQuery;
import com.kairos.dto.ProductSaveRequest;
import com.kairos.dto.ProductVO;
import com.kairos.entity.Product;
import com.kairos.mapper.ProductMapper;

/**
 * <p>
 *      商品分页查询测试
 *      覆盖关键字过滤、排序、分页、边界归一化
 * </p>
 *
 * @author shankong
 * @since 2026-12-11
 */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "jwt.secret=test-only-jwt-secret-please-change-32bytes",
        "spring.data.redis.database=15"
})
class ProductServiceTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductMapper productMapper;

    /**
     * 清空商品表（含 schema 里的种子商品），保证每个用例从空表开始。
     * 该方法在测试方法内部调用，落在 @Transactional 事务里，测试结束回滚后种子数据自动恢复。
     */
    private void clearProducts() {
        productMapper.delete(new LambdaQueryWrapper<>());
    }

    /** 插入一条测试商品，返回带 id 的实体 */
    private Product createProduct(String name, String subtitle) {
        Product p = new Product();
        p.setName(name);
        p.setSubtitle(subtitle);
        p.setOriginalPrice(new BigDecimal("99.00"));
        p.setStatus(1);
        productMapper.insert(p);
        return p;
    }

    /** 构造分页参数 */
    private PageQuery query(int page, int size) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        return q;
    }

    @Test
    void pageNoKeywordReturnsAllOrderedByIdDesc() {
        clearProducts();
        Product a = createProduct("商品A", "副标题A");
        Product b = createProduct("商品B", "副标题B");
        Product c = createProduct("商品C", "副标题C");

        PageResult<ProductVO> result = productService.page(query(1, 10), null);

        assertEquals(3, result.getTotal());
        assertEquals(3, result.getList().size());
        // 按 id 倒序：最后插入的排最前
        assertEquals(c.getId(), result.getList().get(0).getId());
        assertEquals(a.getId(), result.getList().get(2).getId());
    }

    @Test
    void pageKeywordMatchesName() {
        clearProducts();
        createProduct("苹果手机", "旗舰机型");
        createProduct("小米手机", "性价比之选");

        PageResult<ProductVO> result = productService.page(query(1, 10), "苹果");

        assertEquals(1, result.getTotal());
        assertEquals("苹果手机", result.getList().get(0).getName());
    }

    @Test
    void pageKeywordMatchesSubtitle() {
        clearProducts();
        createProduct("Kairos 礼盒", "恰逢其时，限量发售");
        createProduct("普通商品", "日常用品");

        // 关键字只命中副标题，不命中名称
        PageResult<ProductVO> result = productService.page(query(1, 10), "限量");

        assertEquals(1, result.getTotal());
        assertEquals("Kairos 礼盒", result.getList().get(0).getName());
    }

    @Test
    void pageKeywordMatchesNameOrSubtitle() {
        clearProducts();
        createProduct("限量款手表", "经典设计");
        createProduct("经典帆布鞋", "限量联名");

        // "限量" 分别命中第一条的名称、第二条的副标题，OR 语义应同时返回
        PageResult<ProductVO> result = productService.page(query(1, 10), "限量");

        assertEquals(2, result.getTotal());
    }

    @Test
    void pageKeywordNoMatchReturnsEmpty() {
        clearProducts();
        createProduct("苹果手机", "旗舰机型");

        PageResult<ProductVO> result = productService.page(query(1, 10), "不存在的关键字");

        assertEquals(0, result.getTotal());
        assertTrue(result.getList().isEmpty());
    }

    @Test
    void pageBlankKeywordActsLikeNoFilter() {
        clearProducts();
        createProduct("苹果手机", "旗舰机型");
        createProduct("小米手机", "性价比之选");

        // 全空白关键字等价于不过滤
        PageResult<ProductVO> result = productService.page(query(1, 10), "   ");

        assertEquals(2, result.getTotal());
    }

    @Test
    void pageSecondPageReturnsCorrectSlice() {
        clearProducts();
        // 插入 12 条，size=5 → 共 3 页，第 2 页应有 5 条
        for (int i = 1; i <= 12; i++) {
            createProduct("商品" + i, "副标题" + i);
        }

        PageResult<ProductVO> result = productService.page(query(2, 5), null);

        assertEquals(12, result.getTotal());
        assertEquals(5, result.getList().size());
        // 第 2 页取的是 id 倒序后的第 6~10 名，即 "商品7" ~ "商品3"
        List<ProductVO> list = result.getList();
        assertEquals("商品7", list.get(0).getName());
        assertEquals("商品3", list.get(4).getName());
    }

    @Test
    void pageQueryNormalizesInvalidPageAndSize() {
        clearProducts();
        // page=0、size=0 应被 PageQuery 归一化为默认 1/10，而不是报错或返回空
        PageResult<ProductVO> result = productService.page(query(0, 0), null);

        assertEquals(1, result.getPage());
        assertEquals(10, result.getSize());
    }

    @Test
    void createDefaultsStatusToOneAndReturnsId() {
        clearProducts();
        ProductSaveRequest req = new ProductSaveRequest();
        req.setName("新商品");
        req.setOriginalPrice(new BigDecimal("199.00"));
        // 不设置 status

        Long id = productService.create(req);

        assertNotNull(id);
        Product saved = productMapper.selectById(id);
        assertEquals("新商品", saved.getName());
        assertEquals(1, saved.getStatus());
        assertEquals(0, saved.getOriginalPrice().compareTo(new BigDecimal("199.00")));
    }

    @Test
    void createPersistsAllFields() {
        clearProducts();
        ProductSaveRequest req = new ProductSaveRequest();
        req.setName("旗舰手机");
        req.setSubtitle("年度旗舰");
        req.setImageUrl("http://img/1.png");
        req.setDescription("描述");
        req.setOriginalPrice(new BigDecimal("6999.00"));
        req.setStatus(0);

        Long id = productService.create(req);

        Product saved = productMapper.selectById(id);
        assertEquals("旗舰手机", saved.getName());
        assertEquals("年度旗舰", saved.getSubtitle());
        assertEquals(0, saved.getStatus());
        assertEquals(0, saved.getOriginalPrice().compareTo(new BigDecimal("6999.00")));
    }

    @Test
    void updateModifiesExistingProduct() {
        clearProducts();
        Product p = createProduct("旧名字", "旧副标题");

        ProductSaveRequest req = new ProductSaveRequest();
        req.setName("新名字");
        req.setSubtitle("新副标题");
        req.setOriginalPrice(new BigDecimal("199.00"));
        req.setStatus(0);
        productService.update(p.getId(), req);

        Product saved = productMapper.selectById(p.getId());
        assertEquals("新名字", saved.getName());
        assertEquals("新副标题", saved.getSubtitle());
        assertEquals(0, saved.getStatus());
        assertEquals(0, saved.getOriginalPrice().compareTo(new BigDecimal("199.00")));
    }

    @Test
    void updateNonexistentProductThrowsNotFound() {
        clearProducts();
        ProductSaveRequest req = new ProductSaveRequest();
        req.setName("随便");
        req.setOriginalPrice(new BigDecimal("1.00"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> productService.update(999999L, req));
        assertEquals(ResultCode.PRODUCT_NOT_FOUND, ex.getResultCode());
    }

    @Test
    void deleteRemovesExistingProduct() {
        clearProducts();
        Product p = createProduct("待删除", "副标题");

        productService.delete(p.getId());

        assertNull(productMapper.selectById(p.getId()));
    }

    @Test
    void deleteNonexistentProductThrowsNotFound() {
        clearProducts();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> productService.delete(999999L));
        assertEquals(ResultCode.PRODUCT_NOT_FOUND, ex.getResultCode());
    }
}

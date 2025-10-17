package com.example.demo.controller;

import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.demo.commom.Result;
import com.example.demo.entity.Book;
import com.example.demo.mapper.BookMapper;
import com.example.demo.utils.QueryOptimizer;
import com.example.demo.utils.ShardingStrategy;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/book")
public class BookController {

    @Resource
    BookMapper bookMapper;

    @Resource
    private ShardingStrategy shardingStrategy;

    @Resource
    private QueryOptimizer queryOptimizer;

    // 创建线程池用于并行查询
    private final ExecutorService executorService = Executors.newFixedThreadPool(3);

    /**
     * 保存图书 - 根据ID自动分片
     */
    @PostMapping
    public Result<?> save(@RequestBody Book book) {
        System.out.println("=== 插入操作分片过程 ===");

        if (book.getId() == null) {
            // 如果没有ID，生成一个随机ID用于分片
            book.setId((int) (System.currentTimeMillis() % 1000000));
        }

        String dataSource = shardingStrategy.determineDataSource(Long.valueOf(book.getId()));
        System.out.println("1. 计算分片: 图书ID=" + book.getId() + " -> 数据源=" + dataSource);

        // 手动切换数据源
        DynamicDataSourceContextHolder.push(dataSource);
        try {
            bookMapper.insert(book);
            System.out.println("2. 在 " + dataSource + " 插入数据成功");
            return Result.success();
        } finally {
            DynamicDataSourceContextHolder.clear();
        }
    }

    /**
     * 更新图书 - 根据ID路由到对应数据源
     */
    @PutMapping
    public Result<?> update(@RequestBody Book book) {
        if (book.getId() == null) {
            return Result.error("505", "图书ID不能为空");
        }

        String dataSource = shardingStrategy.determineDataSource(Long.valueOf(book.getId()));
        System.out.println("更新操作路由到数据源: " + dataSource);

        DynamicDataSourceContextHolder.push(dataSource);
        try {
            bookMapper.updateById(book);
            return Result.success();
        } finally {
            DynamicDataSourceContextHolder.clear();
        }
    }

    /**
     * 批量删除 - 根据ID分别路由到对应数据源
     */
    @PostMapping("/deleteBatch")
    public Result<?> deleteBatch(@RequestBody List<Integer> ids) {
        System.out.println("=== 批量删除分片过程 ===");

        for (Integer id : ids) {
            String dataSource = shardingStrategy.determineDataSource(id.longValue());
            System.out.println("删除ID=" + id + " -> 数据源=" + dataSource);

            DynamicDataSourceContextHolder.push(dataSource);
            try {
                bookMapper.deleteById(id);
            } finally {
                DynamicDataSourceContextHolder.clear();
            }
        }
        return Result.success();
    }

    /**
     * 删除图书 - 根据ID路由到对应数据源
     */
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        String dataSource = shardingStrategy.determineDataSource(id);
        System.out.println("删除操作路由到数据源: " + dataSource);

        DynamicDataSourceContextHolder.push(dataSource);
        try {
            bookMapper.deleteById(id);
            return Result.success();
        } finally {
            DynamicDataSourceContextHolder.clear();
        }
    }

    /**
     * 根据ID查询图书 - 展示查询分解过程
     */
    @GetMapping("/{id}")
    public Result<?> getById(@PathVariable Long id) {
        // 展示查询分解过程
        queryOptimizer.demonstrateQueryProcess(id, shardingStrategy);

        String dataSource = shardingStrategy.determineDataSource(id);

        return queryOptimizer.executeWithLog("单点查询ID=" + id, () -> {
            DynamicDataSourceContextHolder.push(dataSource);
            try {
                Book book = bookMapper.selectById(id);
                return Result.success(book);
            } finally {
                DynamicDataSourceContextHolder.clear();
            }
        });
    }

    /**
     * 多条件分页查询 - 并行查询所有数据源并合并结果
     */
    @GetMapping
    public Result<?> findPage(@RequestParam(defaultValue = "1") Integer pageNum,
                              @RequestParam(defaultValue = "10") Integer pageSize,
                              @RequestParam(defaultValue = "") String search1,
                              @RequestParam(defaultValue = "") String search2,
                              @RequestParam(defaultValue = "") String search3) {

        System.out.println("=== 并行查询分解过程 ===");
        System.out.println("1. 解析查询条件: ISBN=" + search1 + ", 书名=" + search2 + ", 作者=" + search3);
        System.out.println("2. 创建并行查询任务到三个数据源");

        long startTime = System.currentTimeMillis();

        // 并行查询三个数据源
        List<CompletableFuture<Page<Book>>> futures = new ArrayList<>();
        String[] dataSources = {"master", "site2", "site3"};

        for (String dataSource : dataSources) {
            CompletableFuture<Page<Book>> future = CompletableFuture.supplyAsync(() -> {
                return queryOptimizer.executeWithLog("查询数据源 " + dataSource, () -> {
                    DynamicDataSourceContextHolder.push(dataSource);
                    try {
                        LambdaQueryWrapper<Book> wrapper = Wrappers.<Book>lambdaQuery();
                        if (StringUtils.isNotBlank(search1)) {
                            wrapper.like(Book::getIsbn, search1);
                        }
                        if (StringUtils.isNotBlank(search2)) {
                            wrapper.like(Book::getName, search2);
                        }
                        if (StringUtils.isNotBlank(search3)) {
                            wrapper.like(Book::getAuthor, search3);
                        }
                        return bookMapper.selectPage(new Page<>(1, Integer.MAX_VALUE), wrapper);
                    } finally {
                        DynamicDataSourceContextHolder.clear();
                    }
                });
            }, executorService);
            futures.add(future);
        }

        // 等待所有查询完成并合并结果
        List<Page<Book>> results = futures.stream()
                .map(CompletableFuture::join)
                .collect(Collectors.toList());

        // 合并所有记录
        List<Book> allRecords = new ArrayList<>();
        for (Page<Book> result : results) {
            allRecords.addAll(result.getRecords());
        }

        // 内存分页
        int fromIndex = (pageNum - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, allRecords.size());

        if (fromIndex > allRecords.size()) {
            fromIndex = allRecords.size();
        }
        if (fromIndex < 0) {
            fromIndex = 0;
        }

        List<Book> pageRecords = allRecords.subList(fromIndex, toIndex);

        Page<Book> finalPage = new Page<>(pageNum, pageSize);
        finalPage.setRecords(pageRecords);
        finalPage.setTotal(allRecords.size());

        long endTime = System.currentTimeMillis();
        System.out.println("3. 并行查询完成，总记录数: " + allRecords.size() + ", 总耗时: " + (endTime - startTime) + "ms");

        return Result.success(finalPage);
    }

    /**
     * 专门用于展示查询优化过程的接口
     */
    @GetMapping("/demo/optimization")
    public Result<?> demonstrateOptimization() {
        System.out.println("\n" + "========================================");
        System.out.println("图书馆系统查询优化演示");
        System.out.println("\n" + "========================================");

        // 演示1: 精确查询
        System.out.println("\n--- 演示1: 精确查询（直接路由）---");
        getById(123L);

        // 演示2: 并行查询
        System.out.println("\n--- 演示2: 并行查询（广播查询）---");
        findPage(1, 10, "", "Spring", "");

        // 演示3: 统计查询
        System.out.println("\n--- 演示3: 统计查询（聚合查询）---");
        countBooks();

        return Result.success("查询优化演示完成，请查看控制台输出");
    }

    /**
     * 统计图书总数 - 展示聚合查询过程
     */
    @GetMapping("/count")
    public Result<?> countBooks() {
        System.out.println("=== 聚合查询分解过程 ===");

        List<CompletableFuture<Integer>> futures = new ArrayList<>();
        String[] dataSources = {"master", "site2", "site3"};

        for (String dataSource : dataSources) {
            CompletableFuture<Integer> future = CompletableFuture.supplyAsync(() -> {
                return queryOptimizer.executeWithLog("统计 " + dataSource, () -> {
                    DynamicDataSourceContextHolder.push(dataSource);
                    try {
                        return bookMapper.selectCount(null);
                    } finally {
                        DynamicDataSourceContextHolder.clear();
                    }
                });
            }, executorService);
            futures.add(future);
        }

        // 合并统计结果
        int total = futures.stream()
                .map(CompletableFuture::join)
                .mapToInt(Integer::intValue)
                .sum();

        System.out.println("聚合查询完成，总图书数量: " + total);
        return Result.success(total);
    }

    /**
     * 根据书名查询 - 展示哈希分片过程
     */
    @GetMapping("/search/title")
    public Result<?> searchByTitle(@RequestParam String title) {
        System.out.println("=== 哈希分片查询过程 ===");
        System.out.println("1. 计算书名哈希值: " + title.hashCode());

        String dataSource = shardingStrategy.determineDataSourceByTitle(title);
        System.out.println("2. 路由到数据源: " + dataSource);

        DynamicDataSourceContextHolder.push(dataSource);
        try {
            LambdaQueryWrapper<Book> wrapper = Wrappers.<Book>lambdaQuery();
            wrapper.like(Book::getName, title);
            List<Book> books = bookMapper.selectList(wrapper);

            System.out.println("3. 在 " + dataSource + " 中找到 " + books.size() + " 条记录");
            return Result.success(books);
        } finally {
            DynamicDataSourceContextHolder.clear();
        }
    }
}
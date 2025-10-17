// 创建查询优化器
package com.example.demo.utils;

import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
public class QueryOptimizer {

    /**
     * 带日志的执行方法，用于展示查询过程
     */
    public <T> T executeWithLog(String operation, Supplier<T> supplier) {
        long startTime = System.currentTimeMillis();
        System.out.println("[" + operation + "] 开始执行，时间：" + startTime);

        try {
            T result = supplier.get();
            long endTime = System.currentTimeMillis();
            System.out.println("[" + operation + "] 执行完成，耗时：" + (endTime - startTime) + "ms");
            return result;
        } catch (Exception e) {
            System.out.println("[" + operation + "] 执行失败，错误：" + e.getMessage());
            throw e;
        }
    }

    /**
     * 展示查询分解过程
     */
    public void demonstrateQueryProcess(Long bookId, ShardingStrategy shardingStrategy) {
        System.out.println("=== 查询分解与优化过程 ===");
        System.out.println("1. 解析查询条件: bookId=" + bookId);

        String dataSource = shardingStrategy.determineDataSource(bookId);
        System.out.println("2. 路由到数据源: " + dataSource);

        System.out.println("3. 在 " + dataSource + " 执行单点查询");
        System.out.println("4. 返回精确结果，避免全表扫描");
    }
}
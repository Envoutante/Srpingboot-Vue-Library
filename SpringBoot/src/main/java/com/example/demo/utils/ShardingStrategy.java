// 创建分片策略类
package com.example.demo.utils;

import org.springframework.stereotype.Component;

@Component
public class ShardingStrategy {

    /**
     * 根据图书ID确定数据源
     */
    public String determineDataSource(Long bookId) {
        if (bookId == null) {
            return "master"; // 默认数据源
        }
        int shard = (int) (bookId % 3);
        switch (shard) {
            case 0:
                return "master";
            case 1:
                return "site2";
            case 2:
                return "site3";
            default:
                return "master";
        }
    }

    /**
     * 根据书名哈希确定数据源
     */
    public String determineDataSourceByTitle(String title) {
        if (title == null || title.isEmpty()) {
            return "master";
        }
        int hash = Math.abs(title.hashCode());
        return determineDataSource((long) hash);
    }
}
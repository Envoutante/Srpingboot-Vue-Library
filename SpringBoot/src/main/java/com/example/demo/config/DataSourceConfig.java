package com.example.demo.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class DataSourceConfig {

    /**
     * 创建 site1 的数据源，并标记为 @Primary
     */
    @Primary
    @Bean(name = "site1DataSource")
    @ConfigurationProperties(prefix = "datasource.site1")
    public DataSource site1DataSource() {
        // 添加调试代码
        DataSource dataSource = DataSourceBuilder.create().build();
        HikariDataSource hikariDataSource = (HikariDataSource) dataSource;
        System.out.println("site1DataSource created. JDBC URL: " + hikariDataSource.getJdbcUrl());
        System.out.println("site1DataSource created. Username: " + hikariDataSource.getUsername());
        return dataSource;

        // return DataSourceBuilder.create().build();
    }

    /**
     * 创建 site2 的数据源
     */
    @Bean(name = "site2DataSource")
    @ConfigurationProperties(prefix = "datasource.site2")
    public DataSource site2DataSource() {
        return DataSourceBuilder.create().build();
    }

    /**
     * 创建 site3 的数据源
     */
    @Bean(name = "site3DataSource")
    @ConfigurationProperties(prefix = "datasource.site3")
    public DataSource site3DataSource() {
        return DataSourceBuilder.create().build();
    }

    /**
     * 核心动态数据源
     */
    @Bean
    public DataSource dynamicDataSource(DataSource site1DataSource, DataSource site2DataSource, DataSource site3DataSource) {
        DynamicDataSource dynamicDataSource = new DynamicDataSource();
        Map<Object, Object> dataSourceMap = new HashMap<>();
        dataSourceMap.put("site1DataSource", site1DataSource);
        dataSourceMap.put("site2DataSource", site2DataSource);
        dataSourceMap.put("site3DataSource", site3DataSource);

        // 将 dynamicDataSource 设置为默认数据源
        dynamicDataSource.setDefaultTargetDataSource(site1DataSource);
        dynamicDataSource.setTargetDataSources(dataSourceMap);
        return dynamicDataSource;
    }

    /**
     * 动态数据源路由类
     */
    static class DynamicDataSource extends AbstractRoutingDataSource {
        @Override
        protected Object determineCurrentLookupKey() {
            return DataSourceContextHolder.getDataSourceType();
        }
    }
}

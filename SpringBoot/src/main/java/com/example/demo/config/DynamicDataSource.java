package com.example.demo.config;

import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

public class DynamicDataSource extends AbstractRoutingDataSource {

    /**
     * 这个方法用来决定使用哪个数据源
     * 返回的字符串就是我们在DataSourceConfig中配置的Bean的名字，如 "site1DataSource"
     */
    @Override
    protected Object determineCurrentLookupKey() {
        return DataSourceContextHolder.getDataSourceType();
    }
}

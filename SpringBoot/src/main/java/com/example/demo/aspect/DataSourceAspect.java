package com.example.demo.aspect;

import com.example.demo.annotation.TargetDataSource;
import com.example.demo.config.DataSourceContextHolder;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

@Aspect
@Component
@Order(-1)
public class DataSourceAspect {

    // 定义所有可用的数据源
    private static final List<String> DATA_SOURCE_KEYS = Arrays.asList("site1DataSource", "site2DataSource", "site3DataSource");
    private final Random random = new Random();

    @Around("@within(com.example.demo.annotation.TargetDataSource) || @annotation(com.example.demo.annotation.TargetDataSource) || execution(* com.example.demo.controller..*(..))")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        String dataSourceKey = getDataSourceKeyFromAnnotation(point);

        // 【核心修改】如果注解没有指定，则随机选择一个数据源
        if (!StringUtils.hasText(dataSourceKey)) {
            dataSourceKey = getRandomDataSourceKey();
        }

        if (StringUtils.hasText(dataSourceKey)) {
            DataSourceContextHolder.setDataSourceType(dataSourceKey);
        }

        try {
            return point.proceed();
        } finally {
            DataSourceContextHolder.clearDataSourceType();
        }
    }

    /**
     * 随机获取一个数据源的Key
     */
    private String getRandomDataSourceKey() {
        int randomIndex = random.nextInt(DATA_SOURCE_KEYS.size());
        return DATA_SOURCE_KEYS.get(randomIndex);
    }

    /**
     * 从注解中获取数据源key (保留此方法以备将来需要)
     */
    private String getDataSourceKeyFromAnnotation(ProceedingJoinPoint point) {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        TargetDataSource targetDataSource = method.getAnnotation(TargetDataSource.class);
        if (targetDataSource == null) {
            targetDataSource = point.getTarget().getClass().getAnnotation(TargetDataSource.class);
        }
        return targetDataSource != null ? targetDataSource.value() : null;
    }
}

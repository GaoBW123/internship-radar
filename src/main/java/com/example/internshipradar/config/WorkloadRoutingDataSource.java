package com.example.internshipradar.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
public class WorkloadRoutingDataSource extends AbstractRoutingDataSource {

    private final Map<WorkloadPool, AtomicLong> routeCounts = new EnumMap<>(WorkloadPool.class);

    public WorkloadRoutingDataSource() {
        for (WorkloadPool pool : WorkloadPool.values()) {
            routeCounts.put(pool, new AtomicLong());
        }
    }

    @Override
    protected Object determineCurrentLookupKey() {
        WorkloadPool pool = WorkloadContext.current();
        routeCounts.get(pool).incrementAndGet();
        return pool;
    }

    public Map<WorkloadPool, Long> routeCounts() {
        Map<WorkloadPool, Long> result = new EnumMap<>(WorkloadPool.class);
        routeCounts.forEach((pool, count) -> result.put(pool, count.get()));
        return result;
    }
}

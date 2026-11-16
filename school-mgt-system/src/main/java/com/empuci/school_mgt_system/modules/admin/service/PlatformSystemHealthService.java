package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformHealthMetricItem;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSystemHealthResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;

import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.stereotype.Service;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PlatformSystemHealthService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    private final HealthEndpoint healthEndpoint;

    public PlatformSystemHealthResponse getSystemDiagnostics() {
        long timestamp = System.currentTimeMillis();

        // 1. Verify Platform Database Connectivity Context
        PlatformHealthMetricItem platformDbMetric;
        try {
            adminEntityManager.createNativeQuery("SELECT 1").getSingleResult();
            platformDbMetric = new PlatformHealthMetricItem("UP", "Connection verification successful.");
        } catch (Exception ex) {
            platformDbMetric = new PlatformHealthMetricItem("DOWN", "Error: " + ex.getMessage());
        }

        // 2. Verify School Multi-Tenant Database Connectivity Context
        PlatformHealthMetricItem schoolDbMetric;
        try {
            schoolEntityManager.createNativeQuery("SELECT 1").getSingleResult();
            schoolDbMetric = new PlatformHealthMetricItem("UP", "Connection verification successful.");
        } catch (Exception ex) {
            schoolDbMetric = new PlatformHealthMetricItem("DOWN", "Error: " + ex.getMessage());
        }

        // 3. Evaluate Physical Infrastructure Disk Storage Capacity
        File root = new File("/");
        long totalSpace = root.getTotalSpace() / (1024 * 1024); // Convert to MB
        long freeSpace = root.getFreeSpace() / (1024 * 1024);
        long usedSpace = totalSpace - freeSpace;
        String diskDetails = String.format("Used: %d MB / Total: %d MB (Free: %d MB)", usedSpace, totalSpace, freeSpace);
        PlatformHealthMetricItem diskMetric = new PlatformHealthMetricItem(freeSpace > 1024 ? "UP" : "WARN", diskDetails);

        // 4. Sample Live Hardware Runtime Memory Thresholds
        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory() / (1024 * 1024);
        long allocatedMemory = runtime.totalMemory() / (1024 * 1024);
        long freeMemory = runtime.freeMemory() / (1024 * 1024);
        long actualUsedMemory = allocatedMemory - freeMemory;
        String memoryDetails = String.format("Used: %d MB / Allocated: %d MB (Max: %d MB)", actualUsedMemory, allocatedMemory, maxMemory);
        PlatformHealthMetricItem memoryMetric = new PlatformHealthMetricItem("UP", memoryDetails);

        // 5. Gather Processing Unit Core Telemetry Performance Pointers
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        Map<String, Object> cpuMap = new HashMap<>();
        cpuMap.put("architecture", osBean.getName() + " (" + osBean.getArch() + ")");
        cpuMap.put("availableProcessors", osBean.getAvailableProcessors());
        cpuMap.put("systemLoadAverage", osBean.getSystemLoadAverage());

        // 6. Aggregate Global Status String
        String overallStatus = "UP";
        if ("DOWN".equals(platformDbMetric.status()) || "DOWN".equals(schoolDbMetric.status())) {
            overallStatus = "DOWN";
        } else if ("WARN".equals(diskMetric.status())) {
            overallStatus = "DEGRADED";
        }

        return new PlatformSystemHealthResponse(
                overallStatus,
                timestamp,
                platformDbMetric,
                schoolDbMetric,
                diskMetric,
                memoryMetric,
                cpuMap
        );
    }
}

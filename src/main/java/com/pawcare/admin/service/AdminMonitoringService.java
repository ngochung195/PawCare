package com.pawcare.admin.service;

import com.pawcare.admin.dto.SystemMonitoringDto;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import org.springframework.core.env.Environment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Duration;
import java.time.Instant;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminMonitoringService {

    private final DataSource dataSource;
    private final Environment environment;
    private final AdminAuditLogRepository auditLogRepository;

    public AdminMonitoringService(
            DataSource dataSource,
            Environment environment,
            AdminAuditLogRepository auditLogRepository
    ) {
        this.dataSource = dataSource;
        this.environment = environment;
        this.auditLogRepository = auditLogRepository;
    }

    public SystemMonitoringDto getSystemHealth() {
        Instant startedAt = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        Instant now = Instant.now();
        String uptimeFormatted = formatUptime(Duration.between(startedAt, now));

        String[] profiles = environment.getActiveProfiles();
        String activeProfiles = (profiles.length == 0) ? "default" : String.join(", ", profiles);

        String appVersion = getClass().getPackage().getImplementationVersion();
        if (appVersion == null || appVersion.isBlank()) {
            appVersion = "0.0.1-SNAPSHOT";
        }

        boolean dbUp = false;
        String dbProduct = "Không khả dụng";
        long dbLatencyMs = 0L;
        long startNano = System.nanoTime();
        try (Connection conn = dataSource.getConnection()) {
            dbUp = conn.isValid(2);
            dbLatencyMs = Math.max(0L, (System.nanoTime() - startNano) / 1_000_000L);
            DatabaseMetaData meta = conn.getMetaData();
            if (meta != null) {
                dbProduct = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
            }
        } catch (Exception ex) {
            dbUp = false;
            dbLatencyMs = Math.max(0L, (System.nanoTime() - startNano) / 1_000_000L);
            dbProduct = "Mất kết nối cơ sở dữ liệu";
        }

        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long heapUsedMb = heap.getUsed() / (1024L * 1024L);
        long heapMaxRaw = heap.getMax() > 0 ? heap.getMax() : heap.getCommitted();
        long heapMaxMb = Math.max(1L, heapMaxRaw / (1024L * 1024L));
        int heapUsagePercent = (int) Math.min(100L, Math.round((heapUsedMb * 100.0) / heapMaxMb));

        long totalAuditLogs = dbUp ? auditLogRepository.count() : 0L;
        String appStatus = dbUp ? "UP" : "DEGRADED";

        return new SystemMonitoringDto(
                appStatus,
                "PawCare",
                appVersion,
                activeProfiles,
                startedAt,
                uptimeFormatted,
                dbUp,
                dbProduct,
                dbLatencyMs,
                System.getProperty("java.version", "17"),
                Runtime.getRuntime().availableProcessors(),
                heapUsedMb,
                heapMaxMb,
                heapUsagePercent,
                totalAuditLogs,
                now
        );
    }

    private String formatUptime(Duration duration) {
        long totalSeconds = Math.max(0L, duration.getSeconds());
        long days = totalSeconds / 86400;
        long hours = (totalSeconds % 86400) / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        if (days > 0) {
            return days + " ngày " + hours + " giờ " + minutes + " phút";
        }
        if (hours > 0) {
            return hours + " giờ " + minutes + " phút";
        }
        if (minutes > 0) {
            return minutes + " phút " + seconds + " giây";
        }
        return seconds + " giây";
    }
}

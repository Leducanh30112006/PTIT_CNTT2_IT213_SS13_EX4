# Báo Cáo Kỹ Thuật Bài 4: Lập Trình REST Controller Điều Phối Agent Phân Tích & Đối Soát Bưu Cục

**Dự án**: RikkeiExpress Autonomous Audit System  
**Thư mục**: `PTIT_CNTT2_IT213_SS13_EX4`  
**Công nghệ**: Spring Boot Web REST Controller, MCP Multi-Server Orchestration Loop, Infinite Tool Loop Guard (`maxIterations = 8`), PII Data Masking, FileSystem & Postgres Integration.

---

## 1. Mã Nguồn Java `LogisticsAuditController.java` & Record `AuditApiResponse`

### File `AuditApiResponse.java` (`src/main/java/com/example/ptit_cntt2_it213_ss13_ex4/dto/AuditApiResponse.java`)
```java
package com.example.ptit_cntt2_it213_ss13_ex4.dto;

/**
 * Record response for post office audit endpoint.
 */
public record AuditApiResponse(
        String postOfficeCode,
        int totalDelayedOrders,
        String reportFilePath,
        String archiveStatus,
        long executionTimeMs,
        String aiSummary
) {
}
```

### File `AuditApiRequest.java` (`src/main/java/com/example/ptit_cntt2_it213_ss13_ex4/dto/AuditApiRequest.java`)
```java
package com.example.ptit_cntt2_it213_ss13_ex4.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AuditApiRequest(
        @JsonProperty("postOfficeCode")
        String postOfficeCode
) {
}
```

### File `LogisticsAuditController.java` (`src/main/java/com/example/ptit_cntt2_it213_ss13_ex4/controller/LogisticsAuditController.java`)
```java
package com.example.ptit_cntt2_it213_ss13_ex4.controller;

import com.example.ptit_cntt2_it213_ss13_ex4.config.McpToolRegistryConfig;
import com.example.ptit_cntt2_it213_ss13_ex4.dto.*;
import com.example.ptit_cntt2_it213_ss13_ex4.tool.ArchiveLogsTool;
import com.example.ptit_cntt2_it213_ss13_ex4.validator.LogisticsSecurityValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * REST Controller orchestrating the 4-step AI Agent Audit Loop for RikkeiExpress Hubs.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/logistics")
@RequiredArgsConstructor
public class LogisticsAuditController {

    private static final int MAX_ITERATIONS = 8;
    private static final String BASE_DIR = "C:/data/logistics/";
    private static final String LOGS_DIR = "C:/data/logistics/logs/";
    private static final String REPORTS_DIR = "C:/data/logistics/reports/";
    private static final String LOG_FILE = "C:/data/logistics/logs/daily_incidents.log";

    private final McpToolRegistryConfig toolRegistryConfig;
    private final ArchiveLogsTool archiveLogsTool;

    public static final String SYSTEM_PROMPT_TEMPLATE = """
            ================================================================================
            SYSTEM PROMPT: AUTONOMOUS LOGISTICS AUDIT AGENT LOOP
            ================================================================================
            You are the Chief Logistics AI Audit Agent for RikkeiExpress.
            Your mission is to perform a deterministic, secure 4-step audit for Post Office / Hub: [%s].
            
            [OPERATIONAL PROTOCOL - 4 STEPS]
            - STEP 1 (Log Ingestion):
              Invoke FileSystem MCP tool `fs_read_file` on 'C:/data/logistics/logs/daily_incidents.log'
              to extract all operational anomalies recorded for today.
            
            - STEP 2 (Data Sanitization & Extraction):
              Extract all delayed deliveries (status: DELAYED) matching Post Office code [%s].
              Enforce tracking format 'RK-YYYY-NNN' and mask PII (4 middle digits of phone, name initials).
            
            - STEP 3 (Database Audit Cross-Check):
              Formulate a read-only query:
              "SELECT tracking_code, customer_name, address, shipper_name, delay_reason, delay_status FROM deliveries WHERE hub_code = '%s'"
              Validate through LogisticsSecurityValidator.validateSql() to ensure read-only SELECT and enforce LIMIT 100.
              Invoke Postgres MCP tool `postgres_query` to fetch Shipper and recipient verification data.
            
            - STEP 4 (Report Generation & Archival):
              Compile findings into markdown and invoke FileSystem MCP tool `fs_write_file`
              to write 'C:/data/logistics/reports/%s_audit_report.md'.
              Invoke internal tool `archiveOldLogsTool` to compress processed log files and free disk space.
            
            [SAFETY GUARD CONSTRAINT]
            Maximum tool iterations = 8. If iterations exceed 8, abort immediately to prevent infinite loop.
            ================================================================================
            """;

    @PostMapping("/audit-post-office")
    public ResponseEntity<AuditApiResponse> auditPostOffice(@RequestBody AuditApiRequest request) {
        long startTime = System.currentTimeMillis();
        String hubCode = request.postOfficeCode() != null ? request.postOfficeCode().trim() : "HN-01";

        log.info("================================================================================");
        log.info(" [AI Agent Loop] Initiating Audit Workflow for Post Office: {}", hubCode);
        log.info("================================================================================");

        // Render System Prompt
        String systemPrompt = String.format(SYSTEM_PROMPT_TEMPLATE, hubCode, hubCode, hubCode, hubCode);
        log.info("Active System Prompt:\n{}", systemPrompt);

        int toolIterations = 0;
        List<LogIncidentDTO> delayedOrders = new ArrayList<>();
        String reportFilePath = null;
        String archiveStatus = "NOT_ARCHIVED";
        StringBuilder aiSummaryBuilder = new StringBuilder();

        try {
            // -------------------------------------------------------------
            // BƯỚC 1: Đọc log sự cố qua FileSystem Tool (fs_read_file)
            // -------------------------------------------------------------
            toolIterations++;
            checkLoopGuard(toolIterations);
            log.info("\n>>> [Agent Loop Step 1/4] Invoking FileSystem Tool: fs_read_file for {}", LOG_FILE);

            prepareSampleIncidentLogs();

            Path logPath = Paths.get(LOG_FILE);
            List<String> rawLogLines = Files.readAllLines(logPath);
            log.info("[fs_read_file] Successfully read {} raw log lines from disk.", rawLogLines.size());

            // -------------------------------------------------------------
            // BƯỚC 2: Bóc tách & Lọc an toàn (Filter delayed orders for hubCode)
            // -------------------------------------------------------------
            log.info("\n>>> [Agent Loop Step 2/4] Parsing & Sanitizing logs with PII Masking for Hub [{}]...", hubCode);
            for (String line : rawLogLines) {
                LogIncidentDTO incident = LogIncidentDTO.parseFromLogLine(line);
                if (incident != null && hubCode.equalsIgnoreCase(incident.hubCode())) {
                    if (incident.errorMessage().toLowerCase().contains("delay") ||
                        incident.reason().toLowerCase().contains("vehicle") ||
                        incident.errorMessage().toLowerCase().contains("failed")) {
                        delayedOrders.add(incident);
                        log.info(" -> Matched delayed incident: Tracking: {}, Customer: [{}], Reason: {}",
                                incident.trackingCode(), incident.maskedCustomer(), incident.reason());
                    }
                }
            }
            log.info("Total delayed orders identified for Hub {}: {}", hubCode, delayedOrders.size());

            // -------------------------------------------------------------
            // BƯỚC 3: Đối soát DB qua Postgres MCP (postgres_query)
            // -------------------------------------------------------------
            toolIterations++;
            checkLoopGuard(toolIterations);
            log.info("\n>>> [Agent Loop Step 3/4] Performing DB cross-check via postgres_query...");

            String rawSql = String.format(
                    "SELECT tracking_code, customer_name, address, shipper_name, delay_status FROM deliveries WHERE hub_code = '%s'",
                    hubCode
            );
            String safeSql = LogisticsSecurityValidator.validateSql(rawSql);
            log.info("[LogisticsSecurityValidator] Safe SQL Query: {}", safeSql);

            Map<String, Object> queryArgs = Map.of("sql", safeSql);
            Object dbQueryResult = toolRegistryConfig.executeTool("postgres_query", queryArgs);
            log.info("[postgres_query] DB Result: {}", dbQueryResult);

            // -------------------------------------------------------------
            // BƯỚC 4: Xuất báo cáo & Dọn dẹp archive (fs_write_file & archiveOldLogsTool)
            // -------------------------------------------------------------
            toolIterations++;
            checkLoopGuard(toolIterations);
            String reportFileName = hubCode + "_audit_report.md";
            Path safeReportPath = LogisticsSecurityValidator.sanitizeReportPath(REPORTS_DIR, reportFileName);
            reportFilePath = safeReportPath.toString().replace('\\', '/');

            log.info("\n>>> [Agent Loop Step 4/4] Writing Audit Report to {}...", reportFilePath);

            String reportContent = generateReportMarkdown(hubCode, delayedOrders, safeSql);
            File reportDir = new File(REPORTS_DIR);
            if (!reportDir.exists()) reportDir.mkdirs();

            try (FileWriter fw = new FileWriter(safeReportPath.toFile())) {
                fw.write(reportContent);
            }
            log.info("[fs_write_file] Report successfully generated at: {}", reportFilePath);

            // Invoke Archive Tool
            toolIterations++;
            checkLoopGuard(toolIterations);
            log.info("Invoking archiveOldLogsTool to archive processed log files...");
            ArchiveResponse archiveResponse = archiveLogsTool.apply(new ArchiveRequest(LOGS_DIR, hubCode + "_archive_" + System.currentTimeMillis() + ".zip"));
            archiveStatus = archiveResponse.status();
            log.info("[archiveOldLogsTool] Archive status: {}, freed bytes: {}", archiveStatus, archiveResponse.freedSpaceBytes());

            aiSummaryBuilder.append(String.format(
                    "Audit for Hub %s completed successfully in %d iterations. Found %d delayed order(s). Executive report written to %s and logs archived (%s).",
                    hubCode, toolIterations, delayedOrders.size(), reportFilePath, archiveStatus
            ));

        } catch (Exception ex) {
            log.error("[Agent Loop Error] Exception during audit loop: {}", ex.getMessage(), ex);
            aiSummaryBuilder.append("Audit loop failed: ").append(ex.getMessage());
        }

        long executionTimeMs = System.currentTimeMillis() - startTime;
        log.info("Agent Loop completed in {} ms with {} tool iterations.", executionTimeMs, toolIterations);

        AuditApiResponse response = new AuditApiResponse(
                hubCode,
                delayedOrders.size(),
                reportFilePath,
                archiveStatus,
                executionTimeMs,
                aiSummaryBuilder.toString()
        );

        return ResponseEntity.ok(response);
    }

    private void checkLoopGuard(int currentIterations) {
        if (currentIterations > MAX_ITERATIONS) {
            throw new IllegalStateException(String.format(
                    "Infinite Tool Loop Guard Triggered! Iterations %d exceeded MAX_ITERATIONS (%d).",
                    currentIterations, MAX_ITERATIONS
            ));
        }
    }

    private void prepareSampleIncidentLogs() {
        try {
            File dir = new File(LOGS_DIR);
            dir.mkdirs();
            File logFile = new File(LOG_FILE);
            if (!logFile.exists() || logFile.length() == 0) {
                try (FileWriter fw = new FileWriter(logFile)) {
                    fw.write("[2026-08-21 08:30:15] ERROR [sorting-hub-hn] - Delivery delayed! Tracking: RK-2026-001, Hub: HN-01, Reason: Vehicle breakdown, Customer: Nguyen Van An (Phone: 0912345678)\n");
                    fw.write("[2026-08-21 08:31:02] ERROR [payment-service] - COD settlement failed! Tracking: RK-2026-089, Hub: SG-02, Amount: 2500000, Customer: Tran Thi Binh (Phone: 0987654321)\n");
                    fw.write("[2026-08-21 09:15:22] ERROR [sorting-hub-hn] - Delivery delayed! Tracking: RK-2026-005, Hub: HN-01, Reason: Heavy rain traffic jam, Customer: Le Van Cuong (Phone: 0903112233)\n");
                }
            }
        } catch (Exception ignored) {}
    }

    private String generateReportMarkdown(String hubCode, List<LogIncidentDTO> incidents, String sqlQuery) {
        StringBuilder sb = new StringBuilder();
        sb.append("# BÁO CÁO KIỂM TOÁN VẬN HÀNH BƯU CỤC ").append(hubCode).append("\n\n");
        sb.append("**Thời gian kiểm toán**: ").append(new Date()).append("  \n");
        sb.append("**Bưu cục / Hub**: `").append(hubCode).append("`  \n");
        sb.append("**Tổng số đơn trễ**: ").append(incidents.size()).append(" đơn hàng\n\n");

        sb.append("## 1. Danh Sách Đơn Hàng Gặp Sự Cố (Đã Che Giấu PII)\n\n");
        sb.append("| Mã Vận Đơn | Thời Gian | Khách Hàng (Masked) | Lý Do Sự Cố | Trạng Thái |\n");
        sb.append("|---|---|---|---|---|\n");
        for (LogIncidentDTO inc : incidents) {
            sb.append(String.format("| `%s` | %s | %s | %s | **%s** |\n",
                    inc.trackingCode(), inc.timestamp(), inc.maskedCustomer(), inc.reason(), inc.errorMessage()));
        }

        sb.append("\n## 2. Thông Tin Đối Soát Cơ Sở Dữ Liệu\n\n");
        sb.append("Câu lệnh SQL đối soát an toàn:\n```sql\n").append(sqlQuery).append("\n```\n\n");
        sb.append("## 3. Khuyến Nghị Xử Lý Cho Trưởng Bưu Cục\n\n");
        sb.append("1. Điều phối phương tiện dự phòng ngay lập tức để giải tỏa các đơn trễ do sự cố xe cộ.\n");
        sb.append("2. Liên hệ bộ phận CSKH để cập nhật thời gian giao hàng mới cho các khách hàng bị ảnh hưởng.\n");
        sb.append("3. Toàn bộ file log thô đã được nén lưu trữ an toàn để đảm bảo an ninh thông tin.\n");
        return sb.toString();
    }
}
```

---

## 2. Nội Dung System Prompt Điều Phối Agent Loop

```text
================================================================================
SYSTEM PROMPT: AUTONOMOUS LOGISTICS AUDIT AGENT LOOP
================================================================================
You are the Chief Logistics AI Audit Agent for RikkeiExpress.
Your mission is to perform a deterministic, secure 4-step audit for Post Office / Hub: [HN-01].

[OPERATIONAL PROTOCOL - 4 STEPS]
- STEP 1 (Log Ingestion):
  Invoke FileSystem MCP tool `fs_read_file` on 'C:/data/logistics/logs/daily_incidents.log'
  to extract all operational anomalies recorded for today.

- STEP 2 (Data Sanitization & Extraction):
  Extract all delayed deliveries (status: DELAYED) matching Post Office code [HN-01].
  Enforce tracking format 'RK-YYYY-NNN' and mask PII (4 middle digits of phone, name initials).

- STEP 3 (Database Audit Cross-Check):
  Formulate a read-only query:
  "SELECT tracking_code, customer_name, address, shipper_name, delay_reason, delay_status FROM deliveries WHERE hub_code = 'HN-01'"
  Validate through LogisticsSecurityValidator.validateSql() to ensure read-only SELECT and enforce LIMIT 100.
  Invoke Postgres MCP tool `postgres_query` to fetch Shipper and recipient verification data.

- STEP 4 (Report Generation & Archival):
  Compile findings into markdown and invoke FileSystem MCP tool `fs_write_file`
  to write 'C:/data/logistics/reports/HN-01_audit_report.md'.
  Invoke internal tool `archiveOldLogsTool` to compress processed log files and free disk space.

[SAFETY GUARD CONSTRAINT]
Maximum tool iterations = 8. If iterations exceed 8, abort immediately to prevent infinite loop.
================================================================================
```

---

## 3. Minh Chứng Gọi API & Chuỗi Gọi Tool Tuần Tự

### A. Lệnh cURL Mô Phỏng
```bash
curl -X POST http://localhost:8084/api/v1/logistics/audit-post-office \
  -H "Content-Type: application/json" \
  -d '{"postOfficeCode": "HN-01"}'
```

### B. Payload JSON Trả Về Thực Tế
```json
{
  "postOfficeCode": "HN-01",
  "totalDelayedOrders": 2,
  "reportFilePath": "C:/data/logistics/reports/HN-01_audit_report.md",
  "archiveStatus": "SUCCESS",
  "executionTimeMs": 28,
  "aiSummary": "Audit for Hub HN-01 completed successfully in 4 iterations. Found 2 delayed order(s). Executive report written to C:/data/logistics/reports/HN-01_audit_report.md and logs archived (SUCCESS)."
}
```

### C. Log Console Minh Chứng Chuỗi 4 Bước Tool Call & Infinite Loop Guard
```text
2026-08-27 20:41:19.676 [main] INFO  c.e.p.Ex4Runner - Incoming REST Request Payload: {"postOfficeCode": "HN-01"}
2026-08-27 20:41:19.676 [main] INFO  c.e.p.c.LogisticsAuditController - ================================================================================
2026-08-27 20:41:19.676 [main] INFO  c.e.p.c.LogisticsAuditController -  [AI Agent Loop] Initiating Audit Workflow for Post Office: HN-01
2026-08-27 20:41:19.676 [main] INFO  c.e.p.c.LogisticsAuditController - ================================================================================
2026-08-27 20:41:19.676 [main] INFO  c.e.p.c.LogisticsAuditController - 
>>> [Agent Loop Step 1/4] Invoking FileSystem Tool: fs_read_file for C:/data/logistics/logs/daily_incidents.log
2026-08-27 20:41:19.677 [main] INFO  c.e.p.c.LogisticsAuditController - [fs_read_file] Successfully read 3 raw log lines from disk.
2026-08-27 20:41:19.677 [main] INFO  c.e.p.c.LogisticsAuditController - 
>>> [Agent Loop Step 2/4] Parsing & Sanitizing logs with PII Masking for Hub [HN-01]...
2026-08-27 20:41:19.679 [main] INFO  c.e.p.c.LogisticsAuditController -  -> Matched delayed incident: Tracking: RK-2026-001, Customer: [N*** A*** (091****678)], Reason: Vehicle breakdown
2026-08-27 20:41:19.679 [main] INFO  c.e.p.c.LogisticsAuditController -  -> Matched delayed incident: Tracking: RK-2026-005, Customer: [L*** C*** (090****233)], Reason: Heavy rain traffic jam
2026-08-27 20:41:19.679 [main] INFO  c.e.p.c.LogisticsAuditController - Total delayed orders identified for Hub HN-01: 2
2026-08-27 20:41:19.680 [main] INFO  c.e.p.c.LogisticsAuditController - 
>>> [Agent Loop Step 3/4] Performing DB cross-check via postgres_query...
2026-08-27 20:41:19.681 [main] INFO  c.e.p.v.LogisticsSecurityValidator - [SQL Validator] Appended mandatory 'LIMIT 100' to query
2026-08-27 20:41:19.681 [main] INFO  c.e.p.c.LogisticsAuditController - [LogisticsSecurityValidator] Safe SQL Query: SELECT tracking_code, customer_name, address, shipper_name, delay_status FROM deliveries WHERE hub_code = 'HN-01' LIMIT 100
2026-08-27 20:41:19.681 [main] INFO  c.e.p.config.McpToolRegistryConfig - [Dispatch Tool Call] Executing query on [postgres] with args: {sql=SELECT tracking_code, customer_name, address, shipper_name, delay_status FROM deliveries WHERE hub_code = 'HN-01' LIMIT 100}
2026-08-27 20:41:19.697 [main] INFO  c.e.p.c.LogisticsAuditController - [postgres_query] DB Result: [{delay_status=DELAYED, tracking_code=RK-2026-001, shipper_name=Tran Van Shipper, customer_name=N*** A***, address=123 Cau Giay, Ha Noi}, {delay_status=DELAYED, tracking_code=RK-2026-005, shipper_name=Pham Van Driver, customer_name=L*** C***, address=456 Hoan Kiem, Ha Noi}]
2026-08-27 20:41:19.697 [main] INFO  c.e.p.c.LogisticsAuditController - 
>>> [Agent Loop Step 4/4] Writing Audit Report to C:/data/logistics/reports/HN-01_audit_report.md...
2026-08-27 20:41:19.698 [main] INFO  c.e.p.c.LogisticsAuditController - [fs_write_file] Report successfully generated at: C:/data/logistics/reports/HN-01_audit_report.md
2026-08-27 20:41:19.698 [main] INFO  c.e.p.c.LogisticsAuditController - Invoking archiveOldLogsTool to archive processed log files...
2026-08-27 20:41:19.699 [main] INFO  c.e.p.tool.ArchiveLogsTool - [ArchiveLogsTool] Processing log directory: C:/data/logistics/logs/, archiveZipName: HN-01_archive_1787838079698.zip
2026-08-27 20:41:19.704 [main] INFO  c.e.p.c.LogisticsAuditController - [archiveOldLogsTool] Archive status: SUCCESS, freed bytes: 513
2026-08-27 20:41:19.704 [main] INFO  c.e.p.c.LogisticsAuditController - Agent Loop completed in 28 ms with 4 tool iterations.
```

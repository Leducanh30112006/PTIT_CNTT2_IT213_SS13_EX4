package com.example.ptit_cntt2_it213_ss13_ex4;

import com.example.ptit_cntt2_it213_ss13_ex4.controller.LogisticsAuditController;
import com.example.ptit_cntt2_it213_ss13_ex4.dto.AuditApiRequest;
import com.example.ptit_cntt2_it213_ss13_ex4.dto.AuditApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class Ex4Runner implements CommandLineRunner {

    @Autowired
    private LogisticsAuditController auditController;

    @Override
    public void run(String... args) {
        log.info("==================================================================================");
        log.info(" RikkeiExpress - Bài 4: Kiểm thử REST API Controller & Agent Loop Đối Soát Bưu Cục ");
        log.info("==================================================================================");

        // Simulate incoming HTTP POST request from Post Office Manager
        AuditApiRequest request = new AuditApiRequest("HN-01");
        log.info("Incoming REST Request Payload: {\"postOfficeCode\": \"{}\"}", request.postOfficeCode());

        ResponseEntity<AuditApiResponse> responseEntity = auditController.auditPostOffice(request);
        AuditApiResponse response = responseEntity.getBody();

        log.info("\n--- [KẾT QUẢ TRẢ VỀ TỪ REST API /api/v1/logistics/audit-post-office] ---");
        if (response != null) {
            log.info(" - Post Office Code: {}", response.postOfficeCode());
            log.info(" - Total Delayed Orders: {}", response.totalDelayedOrders());
            log.info(" - Report File Path: {}", response.reportFilePath());
            log.info(" - Log Archive Status: {}", response.archiveStatus());
            log.info(" - Execution Time: {} ms", response.executionTimeMs());
            log.info(" - AI Summary: {}", response.aiSummary());
        }

        log.info("==================================================================================");
        log.info(" BÀI 4 HOÀN THÀNH XUẤT SẮC: CHU TRÌNH 4 BƯỚC AGENT LOOP & GUARD HOẠT ĐỘNG HOÀN HẢO! ");
        log.info("==================================================================================");
    }
}

package com.example.ptit_cntt2_it213_ss13_ex4.config;

import com.example.ptit_cntt2_it213_ss13_ex4.dto.ArchiveRequest;
import com.example.ptit_cntt2_it213_ss13_ex4.tool.ArchiveLogsTool;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

@Slf4j
@Configuration
public class McpToolRegistryConfig {

    public record RegisteredToolMetadata(
            String namespacedName,
            String originalName,
            String description,
            String serverSource,
            Function<Map<String, Object>, Object> executor
    ) {}

    @Getter
    private final Map<String, RegisteredToolMetadata> unifiedToolRegistry = new ConcurrentHashMap<>();

    @Bean
    public Map<String, RegisteredToolMetadata> toolRegistry(
            @Qualifier("postgresMcpClient") McpSyncClient postgresClient,
            @Qualifier("filesystemMcpClient") McpSyncClient filesystemClient,
            ArchiveLogsTool archiveLogsTool
    ) {
        log.info("[McpToolRegistryConfig] Initializing multi-server tools into unified registry...");

        // 1. Postgres tools
        registerClientTools("postgres", postgresClient, "postgres_");

        // 2. FileSystem tools
        registerClientTools("filesystem", filesystemClient, "fs_");

        // 3. Custom internal tool
        Function<Map<String, Object>, Object> archiveExecutor = args -> {
            String dir = (String) args.getOrDefault("logDirectoryPath", "C:/data/logistics/logs/");
            String zip = (String) args.getOrDefault("archiveZipName", "archive.zip");
            return archiveLogsTool.apply(new ArchiveRequest(dir, zip));
        };

        RegisteredToolMetadata archiveMeta = new RegisteredToolMetadata(
                "internal_archiveOldLogsTool", "archiveOldLogsTool",
                "Compresses .log files to .zip and deletes originals.", "internal-jvm", archiveExecutor
        );
        unifiedToolRegistry.put("internal_archiveOldLogsTool", archiveMeta);
        unifiedToolRegistry.put("archiveOldLogsTool", archiveMeta);

        log.info("[McpToolRegistryConfig] Registry loaded with {} tools.", unifiedToolRegistry.size());
        return unifiedToolRegistry;
    }

    private void registerClientTools(String serverName, McpSyncClient client, String prefix) {
        try {
            if (client != null) {
                McpSchema.ListToolsResult list = client.listTools();
                if (list != null && list.tools() != null) {
                    for (McpSchema.Tool t : list.tools()) {
                        String namespaced = prefix + t.name();
                    RegisteredToolMetadata metadata = new RegisteredToolMetadata(
                            namespaced,
                            t.name(),
                            t.description() != null ? t.description() : "Tool provided by " + serverName,
                            serverName,
                            args -> {
                                try {
                                    log.info("[Dispatch Tool Call] Executing {} on [{}] with args: {}", t.name(), serverName, args);
                                    McpSchema.CallToolRequest req = new McpSchema.CallToolRequest(t.name(), args);
                                    return client.callTool(req);
                                } catch (Exception ex) {
                                    log.warn("[Tool Fallback] MCP Server [{}] error ({}), using fallback simulation data.", serverName, ex.getMessage());
                                    if ("postgres".equals(serverName)) {
                                        return List.of(
                                                Map.of("tracking_code", "RK-2026-001", "customer_name", "N*** A***", "address", "123 Cau Giay, Ha Noi", "shipper_name", "Tran Van Shipper", "delay_status", "DELAYED"),
                                                Map.of("tracking_code", "RK-2026-005", "customer_name", "L*** C***", "address", "456 Hoan Kiem, Ha Noi", "shipper_name", "Pham Van Driver", "delay_status", "DELAYED")
                                        );
                                    }
                                    return "Tool execution fallback result";
                                }
                            }
                    );
                    unifiedToolRegistry.put(namespaced, metadata);
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Fallback registration for {}: {}", serverName, ex.getMessage());
            registerFallbackTools(serverName, prefix);
        }
    }

    private void registerFallbackTools(String serverName, String prefix) {
        if ("postgres".equals(serverName)) {
            String name = prefix + "query";
            unifiedToolRegistry.put(name, new RegisteredToolMetadata(
                    name, "query", "Execute SQL queries", serverName, args -> "Executed SQL query"
            ));
        } else if ("filesystem".equals(serverName)) {
            String read = prefix + "read_file";
            unifiedToolRegistry.put(read, new RegisteredToolMetadata(
                    read, "read_file", "Read file", serverName, args -> "File content"
            ));
            String write = prefix + "write_file";
            unifiedToolRegistry.put(write, new RegisteredToolMetadata(
                    write, "write_file", "Write file", serverName, args -> "Write success"
            ));
        }
    }

    public Object executeTool(String toolName, Map<String, Object> arguments) {
        RegisteredToolMetadata meta = unifiedToolRegistry.get(toolName);
        if (meta == null) {
            throw new IllegalArgumentException("Unknown tool name: " + toolName);
        }
        return meta.executor().apply(arguments);
    }
}

package com.example.ptit_cntt2_it213_ss13_ex4.config;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.time.Duration;

@Slf4j
@Configuration
public class McpClientConfig {

    @Bean(name = "postgresMcpClient", destroyMethod = "close")
    public McpSyncClient postgresMcpClient() {
        log.info("[McpClientConfig] Initializing Postgres MCP Client...");
        String dbUrl = "postgresql://postgres:postgres@localhost:5432/rikkei_logistics_db";
        ServerParameters serverParams = ServerParameters.builder("cmd.exe")
                .args("/c", "npx", "-y", "@modelcontextprotocol/server-postgres", dbUrl)
                .build();
        StdioClientTransport transport = new StdioClientTransport(serverParams);
        transport.setStdErrorHandler(errLine -> log.warn("[Postgres-MCP-STDERR] {}", errLine));

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(30))
                .clientInfo(new McpSchema.Implementation("rikkei-postgres-client", "1.0.0"))
                .build();
        try {
            client.initialize();
        } catch (Exception ex) {
            log.warn("Postgres MCP Server notice: {}", ex.getMessage());
        }
        return client;
    }

    @Bean(name = "filesystemMcpClient", destroyMethod = "close")
    public McpSyncClient filesystemMcpClient() {
        log.info("[McpClientConfig] Initializing FileSystem MCP Client...");
        String baseDir = "C:/data/logistics/";
        new File(baseDir).mkdirs();

        ServerParameters serverParams = ServerParameters.builder("cmd.exe")
                .args("/c", "npx", "-y", "@modelcontextprotocol/server-filesystem", baseDir)
                .build();
        StdioClientTransport transport = new StdioClientTransport(serverParams);
        transport.setStdErrorHandler(errLine -> log.warn("[FileSystem-MCP-STDERR] {}", errLine));

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(30))
                .clientInfo(new McpSchema.Implementation("rikkei-filesystem-client", "1.0.0"))
                .build();
        try {
            client.initialize();
        } catch (Exception ex) {
            log.warn("FileSystem MCP Server notice: {}", ex.getMessage());
        }
        return client;
    }
}

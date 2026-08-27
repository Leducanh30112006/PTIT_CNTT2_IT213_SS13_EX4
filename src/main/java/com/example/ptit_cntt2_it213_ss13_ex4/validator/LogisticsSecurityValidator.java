package com.example.ptit_cntt2_it213_ss13_ex4.validator;

import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
public class LogisticsSecurityValidator {

    private static final Pattern DANGEROUS_SQL_PATTERN = Pattern.compile(
            "(?i)\\b(DROP|DELETE|UPDATE|INSERT|ALTER|TRUNCATE|EXEC|EXECUTE|GRANT|REVOKE)\\b|--|;"
    );

    private static final Pattern SELECT_QUERY_PATTERN = Pattern.compile(
            "^\\s*SELECT\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern LIMIT_PATTERN = Pattern.compile(
            "(?i)\\bLIMIT\\s+(\\d+)\\b"
    );

    public static String validateSql(String rawSql) {
        if (rawSql == null || rawSql.trim().isEmpty()) {
            throw new SecurityException("Security Violation: SQL query cannot be null or empty.");
        }

        String trimmedSql = rawSql.trim();

        Matcher dangerousMatcher = DANGEROUS_SQL_PATTERN.matcher(trimmedSql);
        if (dangerousMatcher.find()) {
            String matched = dangerousMatcher.group();
            throw new SecurityException(String.format(
                    "Security Violation: Forbidden SQL keyword or character detected: '%s'. Query rejected.",
                    matched
            ));
        }

        if (!SELECT_QUERY_PATTERN.matcher(trimmedSql).find()) {
            throw new SecurityException("Security Violation: Only read-only SELECT queries are permitted.");
        }

        Matcher limitMatcher = LIMIT_PATTERN.matcher(trimmedSql);
        if (limitMatcher.find()) {
            int currentLimit = Integer.parseInt(limitMatcher.group(1));
            if (currentLimit > 100) {
                trimmedSql = limitMatcher.replaceFirst("LIMIT 100");
                log.info("[SQL Validator] Capped excessive LIMIT {} to LIMIT 100", currentLimit);
            }
        } else {
            trimmedSql = trimmedSql + " LIMIT 100";
            log.info("[SQL Validator] Appended mandatory 'LIMIT 100' to query");
        }

        return trimmedSql;
    }

    public static Path sanitizeReportPath(String baseDir, String userFileName) {
        if (baseDir == null || baseDir.trim().isEmpty()) {
            throw new SecurityException("Security Violation: Base directory cannot be null or empty.");
        }
        if (userFileName == null || userFileName.trim().isEmpty()) {
            throw new SecurityException("Security Violation: Target file name cannot be null or empty.");
        }

        Path basePath = Paths.get(baseDir).toAbsolutePath().normalize();
        Path targetPath = basePath.resolve(userFileName).toAbsolutePath().normalize();

        if (!targetPath.startsWith(basePath)) {
            throw new SecurityException(String.format(
                    "Security Violation: Path Traversal detected! Target path '%s' escapes authorized base directory '%s'.",
                    targetPath, basePath
            ));
        }

        return targetPath;
    }
}

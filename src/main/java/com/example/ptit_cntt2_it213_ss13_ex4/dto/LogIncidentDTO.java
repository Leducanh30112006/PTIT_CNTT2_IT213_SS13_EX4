package com.example.ptit_cntt2_it213_ss13_ex4.dto;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record LogIncidentDTO(
        String timestamp,
        String serviceName,
        String hubCode,
        String trackingCode,
        String maskedCustomer,
        String errorMessage,
        String reason
) {
    private static final Pattern TRACKING_CODE_PATTERN = Pattern.compile("^RK-\\d{4}-\\d{3}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(0\\d{2})\\d{4}(\\d{3})");
    private static final Pattern CUSTOMER_PATTERN = Pattern.compile("^(.*?)(?:\\s*\\((?:Phone:\\s*)?(\\d{10})\\))?$");
    private static final Pattern LOG_LINE_PATTERN = Pattern.compile(
            "\\[(.*?)\\]\\s+(ERROR|WARN|INFO)\\s+\\[(.*?)\\]\\s+-\\s+(.*?)(?:!|\\.)?\\s+Tracking:\\s*([^,\\s]+),\\s*Hub:\\s*([^,\\s]+),(?:\\s*Reason:\\s*([^,]+),)?(?:\\s*Amount:\\s*([^,]+),)?\\s*Customer:\\s*(.*)$"
    );

    public static boolean validateTrackingCode(String code) {
        if (code == null) return false;
        return TRACKING_CODE_PATTERN.matcher(code.trim()).matches();
    }

    public static String maskCustomerInfo(String rawCustomer) {
        if (rawCustomer == null || rawCustomer.trim().isEmpty()) {
            return "Unknown";
        }
        Matcher matcher = CUSTOMER_PATTERN.matcher(rawCustomer.trim());
        if (matcher.find()) {
            String fullName = matcher.group(1) != null ? matcher.group(1).trim() : "";
            String phone = matcher.group(2);
            String maskedName = maskFullName(fullName);
            if (phone != null && !phone.isEmpty()) {
                String maskedPhone = maskPhoneNumber(phone);
                return maskedName + " (" + maskedPhone + ")";
            }
            return maskedName;
        }
        return maskFullName(rawCustomer);
    }

    public static String maskPhoneNumber(String phone) {
        if (phone == null) return "";
        Matcher phoneMatcher = PHONE_PATTERN.matcher(phone.trim());
        if (phoneMatcher.find()) {
            return phoneMatcher.group(1) + "****" + phoneMatcher.group(2);
        }
        return phone;
    }

    public static String maskFullName(String name) {
        if (name == null || name.trim().isEmpty()) return "";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase() + "***";
        } else {
            String firstInitial = parts[0].substring(0, 1).toUpperCase() + "***";
            String lastInitial = parts[parts.length - 1].substring(0, 1).toUpperCase() + "***";
            return firstInitial + " " + lastInitial;
        }
    }

    public static LogIncidentDTO parseFromLogLine(String rawLogLine) {
        if (rawLogLine == null || rawLogLine.trim().isEmpty()) {
            return null;
        }
        Matcher matcher = LOG_LINE_PATTERN.matcher(rawLogLine.trim());
        if (!matcher.find()) {
            return null;
        }
        String timestamp = matcher.group(1);
        String serviceName = matcher.group(3);
        String messageType = matcher.group(4);
        String trackingCode = matcher.group(5);
        String hubCode = matcher.group(6);
        String reason = matcher.group(7) != null ? matcher.group(7).trim() : "N/A";
        String rawCustomer = matcher.group(9);

        String maskedCustomer = maskCustomerInfo(rawCustomer);
        String errorMessage = messageType.trim();

        return new LogIncidentDTO(timestamp, serviceName, hubCode, trackingCode, maskedCustomer, errorMessage, reason);
    }
}

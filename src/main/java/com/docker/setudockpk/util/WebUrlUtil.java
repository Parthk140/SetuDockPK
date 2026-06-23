package com.docker.setudockpk.util;

import org.springframework.core.env.Environment;

public final class WebUrlUtil {
    private WebUrlUtil() {}

    public static String resolveHost(Environment env, String fallback) {
        if (env == null) {
            return fallback;
        }
        String host = env.getProperty("server.address");
        if (host == null || host.isBlank()) {
            return fallback;
        }
        return host.trim();
    }

    public static int resolvePort(Environment env, int fallback) {
        if (env == null) {
            return fallback;
        }
        String portValue = env.getProperty("server.port");
        return parsePort(portValue, fallback);
    }

    public static int parsePort(String portValue, int fallback) {
        if (portValue == null || portValue.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(portValue.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static String buildBaseUrl(String host, int port) {
        String normalizedHost = (host == null || host.isBlank()) ? "localhost" : host.trim();
        if ("0.0.0.0".equals(normalizedHost)) {
            normalizedHost = "localhost";
        }
        if (port <= 0 || port == 80) {
            return "http://" + normalizedHost;
        }
        return "http://" + normalizedHost + ":" + port;
    }
}

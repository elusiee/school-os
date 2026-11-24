package com.empuci.school_mgt_system.security.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app.ratelimiter")
public class RateLimitProperties {

    private boolean enabled = true;
    private String storage = "in-memory";
    private int maxTrackedKeys = 20_000;

    private final Dimension ip = new Dimension(100, 60, true);
    private final Dimension device = new Dimension(100, 60, true);
    private final Dimension account = new Dimension(100, 60, true);
    private final Dimension location = new Dimension(1000, 60, false);

    private final Proxy proxy = new Proxy();
    private final Redis redis = new Redis();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getStorage() {
        return storage;
    }

    public void setStorage(String storage) {
        this.storage = storage;
    }

    public int getMaxTrackedKeys() {
        return maxTrackedKeys;
    }

    public void setMaxTrackedKeys(int maxTrackedKeys) {
        this.maxTrackedKeys = maxTrackedKeys;
    }

    public Dimension getIp() {
        return ip;
    }

    public Dimension getDevice() {
        return device;
    }

    public Dimension getAccount() {
        return account;
    }

    public Dimension getLocation() {
        return location;
    }

    public Proxy getProxy() {
        return proxy;
    }

    public Redis getRedis() {
        return redis;
    }

    public static class Dimension {

        private int limit;
        private long windowSeconds;
        private boolean enabled;
        private String header = "X-Device-Id";

        public Dimension() {
        }

        public Dimension(int limit, long windowSeconds, boolean enabled) {
            this.limit = limit;
            this.windowSeconds = windowSeconds;
            this.enabled = enabled;
        }

        public int getLimit() {
            return limit;
        }

        public void setLimit(int limit) {
            this.limit = limit;
        }

        public long getWindowSeconds() {
            return windowSeconds;
        }

        public void setWindowSeconds(long windowSeconds) {
            this.windowSeconds = windowSeconds;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getHeader() {
            return header;
        }

        public void setHeader(String header) {
            this.header = header;
        }
    }

    public static class Proxy {

        private boolean enabled = false;
        private List<String> trustedProxies = new ArrayList<>();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public List<String> getTrustedProxies() {
            return trustedProxies;
        }

        public void setTrustedProxies(List<String> trustedProxies) {
            this.trustedProxies = trustedProxies;
        }
    }

    public static class Redis {

        private boolean failOpen = false;

        public boolean isFailOpen() {
            return failOpen;
        }

        public void setFailOpen(boolean failOpen) {
            this.failOpen = failOpen;
        }
    }
}
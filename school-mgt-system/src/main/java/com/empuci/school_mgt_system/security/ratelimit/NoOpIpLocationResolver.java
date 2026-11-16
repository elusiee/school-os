package com.empuci.school_mgt_system.security.ratelimit;

public class NoOpIpLocationResolver
        implements IpLocationResolver {

    @Override
    public String resolveLocationKey(String clientIp) {
        return null;
    }
}
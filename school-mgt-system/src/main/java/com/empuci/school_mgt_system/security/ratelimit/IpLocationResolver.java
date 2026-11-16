package com.empuci.school_mgt_system.security.ratelimit;

public interface IpLocationResolver {

    /**
     * Returns a coarse, server-resolved location key,
     * such as a country or region code.
     *
     * Returns null when location is unknown.
     */
    String resolveLocationKey(String clientIp);
}
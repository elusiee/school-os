package com.empuci.school_mgt_system.modules.identity.entity;

import java.util.*;

public record ResourceAccess(
        boolean unrestricted,
        Set<UUID> resourceIds
) {}

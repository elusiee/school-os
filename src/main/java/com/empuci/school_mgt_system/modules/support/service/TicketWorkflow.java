package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The ONLY place that decides which status changes are legal.
 *
 * <pre>
 * Support-agent transitions (PATCH .../status):
 *   OPEN                 -> IN_PROGRESS | WAITING_FOR_CUSTOMER | RESOLVED | CLOSED
 *   IN_PROGRESS          -> WAITING_FOR_CUSTOMER | WAITING_FOR_SUPPORT | RESOLVED | CLOSED
 *   WAITING_FOR_CUSTOMER -> IN_PROGRESS | RESOLVED | CLOSED
 *   WAITING_FOR_SUPPORT  -> IN_PROGRESS | WAITING_FOR_CUSTOMER | RESOLVED | CLOSED
 *   RESOLVED             -> IN_PROGRESS | CLOSED
 *   CLOSED               -> (nothing; only the customer reopen workflow leaves CLOSED)
 *
 * Automatic transitions:
 *   customer reply while WAITING_FOR_CUSTOMER -> IN_PROGRESS
 *   customer reopen of RESOLVED / CLOSED      -> WAITING_FOR_SUPPORT if assigned, else OPEN
 * </pre>
 */
public final class TicketWorkflow {

    private static final Map<TicketStatus, Set<TicketStatus>> AGENT_TRANSITIONS =
            new EnumMap<>(TicketStatus.class);

    static {
        AGENT_TRANSITIONS.put(TicketStatus.OPEN, EnumSet.of(
                TicketStatus.IN_PROGRESS, TicketStatus.WAITING_FOR_CUSTOMER,
                TicketStatus.RESOLVED, TicketStatus.CLOSED));
        AGENT_TRANSITIONS.put(TicketStatus.IN_PROGRESS, EnumSet.of(
                TicketStatus.WAITING_FOR_CUSTOMER, TicketStatus.WAITING_FOR_SUPPORT,
                TicketStatus.RESOLVED, TicketStatus.CLOSED));
        AGENT_TRANSITIONS.put(TicketStatus.WAITING_FOR_CUSTOMER, EnumSet.of(
                TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, TicketStatus.CLOSED));
        AGENT_TRANSITIONS.put(TicketStatus.WAITING_FOR_SUPPORT, EnumSet.of(
                TicketStatus.IN_PROGRESS, TicketStatus.WAITING_FOR_CUSTOMER,
                TicketStatus.RESOLVED, TicketStatus.CLOSED));
        AGENT_TRANSITIONS.put(TicketStatus.RESOLVED, EnumSet.of(
                TicketStatus.IN_PROGRESS, TicketStatus.CLOSED));
        AGENT_TRANSITIONS.put(TicketStatus.CLOSED, EnumSet.noneOf(TicketStatus.class));
    }

    private TicketWorkflow() {
    }

    public static boolean canAgentTransition(TicketStatus from, TicketStatus to) {
        return from != null && to != null && AGENT_TRANSITIONS.get(from).contains(to);
    }

    public static Set<TicketStatus> agentTargets(TicketStatus from) {
        return EnumSet.copyOf(AGENT_TRANSITIONS.get(from));
    }

    /** Status after a customer posts a public reply (replies are rejected on CLOSED / RESOLVED by the service). */
    public static TicketStatus afterCustomerReply(TicketStatus current) {
        return current == TicketStatus.WAITING_FOR_CUSTOMER ? TicketStatus.IN_PROGRESS : current;
    }

    /** Status after a customer reopens a RESOLVED / CLOSED ticket. */
    public static TicketStatus afterReopen(boolean assigned) {
        return assigned ? TicketStatus.WAITING_FOR_SUPPORT : TicketStatus.OPEN;
    }
}

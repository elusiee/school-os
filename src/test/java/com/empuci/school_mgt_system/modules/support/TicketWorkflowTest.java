package com.empuci.school_mgt_system.modules.support;

import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.service.TicketWorkflow;
import org.junit.jupiter.api.Test;

import static com.empuci.school_mgt_system.modules.support.enums.TicketStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class TicketWorkflowTest {

    @Test
    void agentCanFollowTheNormalLifecycle() {
        assertTrue(TicketWorkflow.canAgentTransition(OPEN, IN_PROGRESS));
        assertTrue(TicketWorkflow.canAgentTransition(IN_PROGRESS, WAITING_FOR_CUSTOMER));
        assertTrue(TicketWorkflow.canAgentTransition(WAITING_FOR_CUSTOMER, IN_PROGRESS));
        assertTrue(TicketWorkflow.canAgentTransition(IN_PROGRESS, RESOLVED));
        assertTrue(TicketWorkflow.canAgentTransition(RESOLVED, CLOSED));
    }

    @Test
    void closedTicketsCannotBeMovedByAnAgent() {
        for (TicketStatus target : TicketStatus.values()) {
            assertFalse(TicketWorkflow.canAgentTransition(CLOSED, target), "CLOSED -> " + target);
        }
    }

    @Test
    void invalidJumpsAreRejected() {
        assertFalse(TicketWorkflow.canAgentTransition(OPEN, WAITING_FOR_SUPPORT));
        assertFalse(TicketWorkflow.canAgentTransition(RESOLVED, OPEN));
        assertFalse(TicketWorkflow.canAgentTransition(RESOLVED, WAITING_FOR_CUSTOMER));
        assertFalse(TicketWorkflow.canAgentTransition(IN_PROGRESS, OPEN));
        assertFalse(TicketWorkflow.canAgentTransition(null, OPEN));
    }

    @Test
    void noStatusTransitionsToItself() {
        for (TicketStatus s : TicketStatus.values()) {
            assertFalse(TicketWorkflow.canAgentTransition(s, s), s + " -> " + s);
        }
    }

    @Test
    void customerReplyWhileWaitingMovesBackToInProgress() {
        assertEquals(IN_PROGRESS, TicketWorkflow.afterCustomerReply(WAITING_FOR_CUSTOMER));
        assertEquals(OPEN, TicketWorkflow.afterCustomerReply(OPEN));
        assertEquals(IN_PROGRESS, TicketWorkflow.afterCustomerReply(IN_PROGRESS));
    }

    @Test
    void reopenGoesToWaitingForSupportWhenAssigned() {
        assertEquals(WAITING_FOR_SUPPORT, TicketWorkflow.afterReopen(true));
        assertEquals(OPEN, TicketWorkflow.afterReopen(false));
    }

    @Test
    void onlyResolvedAndClosedAreReopenable() {
        assertTrue(RESOLVED.isReopenable());
        assertTrue(CLOSED.isReopenable());
        assertFalse(OPEN.isReopenable());
        assertFalse(IN_PROGRESS.isReopenable());
    }
}

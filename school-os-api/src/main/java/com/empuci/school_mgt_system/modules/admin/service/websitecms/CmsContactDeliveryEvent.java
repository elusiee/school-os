package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/** Published after a contact-form submission is persisted to the outbox. */
@Getter
public class CmsContactDeliveryEvent extends ApplicationEvent {

    private final UUID outboxId;

    public CmsContactDeliveryEvent(Object source, UUID outboxId) {
        super(source);
        this.outboxId = outboxId;
    }
}
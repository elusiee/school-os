package com.empuci.school_mgt_system.modules.academic.questionbank.entity;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class QuestionBankVersionTopicId implements Serializable {
    private UUID versionId;
    private UUID topicId;
}

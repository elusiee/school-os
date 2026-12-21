package com.empuci.school_mgt_system.modules.academic.questionbank.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "question_bank_version_topics")
@IdClass(QuestionBankVersionTopicId.class)
@Getter
@Setter
@NoArgsConstructor
public class QuestionBankVersionTopic {

    @Id
    @Column(name = "version_id")
    private UUID versionId;

    @Id
    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
}

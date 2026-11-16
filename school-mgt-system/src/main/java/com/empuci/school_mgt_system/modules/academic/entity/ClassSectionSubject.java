package com.empuci.school_mgt_system.modules.academic.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity
@Table(name = "class_section_subjects")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ClassSectionSubject {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

//    @Column(name = "class_section_id", nullable = false)
//    private UUID classSectionId;
//
//    @Column(name = "subject_id", nullable = false)
//    private UUID subjectId;
//
//    @Column(name = "teacher_id")
//    private UUID teacherId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_section_id", nullable = false)
    private ClassSection classSection;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id")
    private User teacher;
}

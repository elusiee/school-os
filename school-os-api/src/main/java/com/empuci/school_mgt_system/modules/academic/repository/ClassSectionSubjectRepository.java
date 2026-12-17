package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ClassSectionSubjectRepository extends JpaRepository<ClassSectionSubject, UUID> {
    java.util.List<ClassSectionSubject> findByClassSectionId(UUID classSectionId);
    java.util.List<ClassSectionSubject> findByClassSectionIdIn(Collection<UUID> classSectionIds);
    java.util.List<ClassSectionSubject> findBySubjectId(UUID subjectId);
    java.util.List<ClassSectionSubject> findByTeacherId(UUID teacherId);
    java.util.Optional<ClassSectionSubject> findByClassSectionIdAndSubjectId(UUID classSectionId, UUID subjectId);
    boolean existsByClassSectionIdAndSubjectId(UUID classSectionId, UUID subjectId);

    @Query("""
    select css from ClassSectionSubject css
    join fetch css.subject
    where css.classSection.id = :sectionId
""")
    List<ClassSectionSubject> findByClassSectionIdWithSubject(@Param("sectionId") UUID sectionId);
}

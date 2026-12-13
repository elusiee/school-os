package com.empuci.school_mgt_system.modules.careers.application.repository;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerApplicationRepository extends JpaRepository<CareerApplication, UUID> {

    @Query("""
            select (count(a) > 0) from CareerApplication a
            where a.candidate.id = :candidateId and a.vacancy.id = :vacancyId
              and a.status in :activeStatuses
            """)
    boolean existsActiveByCandidateAndVacancy(@Param("candidateId") UUID candidateId,
                                              @Param("vacancyId") UUID vacancyId,
                                              @Param("activeStatuses") Collection<CareerApplicationStatus> activeStatuses);

    @Query("""
            select a from CareerApplication a
            join fetch a.vacancy v
            join fetch v.organization o
            left join fetch v.branch b
            where a.candidate.id = :candidateId
            order by a.submittedAt desc
            """)
    Page<CareerApplication> findMine(@Param("candidateId") UUID candidateId, Pageable pageable);

    @Query("""
            select a from CareerApplication a
            join fetch a.vacancy v
            join fetch v.organization o
            left join fetch v.branch b
            where a.candidate.id = :candidateId
            order by a.submittedAt desc
            """)
    List<CareerApplication> findByCandidateIdOrderBySubmittedAtDesc(@Param("candidateId") UUID candidateId);

    @Query("""
            select a from CareerApplication a
            join fetch a.vacancy v
            join fetch v.organization o
            left join fetch v.branch b
            where a.id = :id and a.candidate.id = :candidateId
            """)
    Optional<CareerApplication> findMineById(@Param("id") UUID id, @Param("candidateId") UUID candidateId);

    @Query(value = """
            select a from CareerApplication a
            join a.vacancy v
            join a.candidate c
            left join a.branch b
            where a.organization.id = :organizationId
              and (:branchId is null or b.id = :branchId)
              and (:status is null or a.status = :status)
              and (:vacancyId is null or v.id = :vacancyId)
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.firstName) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.lastName) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.emailNormalized) like lower(concat('%', cast(:q as string), '%')))
            """,
            countQuery = """
            select count(a) from CareerApplication a
            join a.vacancy v
            join a.candidate c
            left join a.branch b
            where a.organization.id = :organizationId
              and (:branchId is null or b.id = :branchId)
              and (:status is null or a.status = :status)
              and (:vacancyId is null or v.id = :vacancyId)
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.firstName) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.lastName) like lower(concat('%', cast(:q as string), '%'))
                   or lower(c.emailNormalized) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<CareerApplication> searchForOrganization(@Param("organizationId") UUID organizationId,
                                                  @Param("branchId") UUID branchId,
                                                  @Param("status") CareerApplicationStatus status,
                                                  @Param("vacancyId") UUID vacancyId,
                                                  @Param("q") String q,
                                                  Pageable pageable);

    @Query("""
            select a from CareerApplication a
            join fetch a.vacancy v
            join fetch a.candidate c
            left join fetch a.branch b
            join fetch a.organization o
            where a.id = :id and a.organization.id = :organizationId
            """)
    Optional<CareerApplication> findByIdAndOrganizationId(@Param("id") UUID id, @Param("organizationId") UUID organizationId);
}


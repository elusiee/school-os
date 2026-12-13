package com.empuci.school_mgt_system.modules.careers.vacancy.repository;

import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CareerVacancyRepository extends JpaRepository<CareerVacancy, UUID> {

    @Query("""
            select v from CareerVacancy v
            join fetch v.organization o
            left join fetch v.branch b
            where v.id = :id and v.status = :status
              and (v.closesAt is null or v.closesAt > :now)
              and (v.publishedAt is null or v.publishedAt <= :now)
              and o.lifecycleStatus = :lifecycleStatus
            """)
    Optional<CareerVacancy> findPublicById(@Param("id") UUID id, @Param("status") CareerVacancyStatus status, @Param("now") Instant now, @Param("lifecycleStatus") OrganizationLifecycleStatus lifecycleStatus);

    @Query(value = """
            select v from CareerVacancy v
            join v.organization o
            left join v.branch b
            where v.status = :status
              and (v.closesAt is null or v.closesAt > :now)
              and (v.publishedAt is null or v.publishedAt <= :now)
              and o.lifecycleStatus = :lifecycleStatus
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.summary,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.description,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.jobCategory,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(o.name,'')) like lower(concat('%', cast(:q as string), '%')))
              and (:category is null or lower(v.jobCategory) = lower(cast(:category as string)))
              and (:employmentType is null or lower(v.employmentType) = lower(cast(:employmentType as string)))
              and (:location is null or lower(coalesce(v.location,'')) like lower(concat('%', cast(:location as string), '%')))
              and (:schoolSlug is null or o.slug = :schoolSlug)
            """,
            countQuery = """
            select count(v) from CareerVacancy v
            join v.organization o
            where v.status = :status
              and (v.closesAt is null or v.closesAt > :now)
              and (v.publishedAt is null or v.publishedAt <= :now)
              and o.lifecycleStatus = :lifecycleStatus
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.summary,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.description,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(v.jobCategory,'')) like lower(concat('%', cast(:q as string), '%'))
                   or lower(coalesce(o.name,'')) like lower(concat('%', cast(:q as string), '%')))
              and (:category is null or lower(v.jobCategory) = lower(cast(:category as string)))
              and (:employmentType is null or lower(v.employmentType) = lower(cast(:employmentType as string)))
              and (:location is null or lower(coalesce(v.location,'')) like lower(concat('%', cast(:location as string), '%')))
              and (:schoolSlug is null or o.slug = :schoolSlug)
            """)
    Page<CareerVacancy> searchPublic(@Param("status") CareerVacancyStatus status,
                                     @Param("now") Instant now,
                                     @Param("lifecycleStatus") OrganizationLifecycleStatus lifecycleStatus,
                                     @Param("q") String q,
                                     @Param("category") String category,
                                     @Param("employmentType") String employmentType,
                                     @Param("location") String location,
                                     @Param("schoolSlug") String schoolSlug,
                                     Pageable pageable);

    @Query("""
            select v from CareerVacancy v
            join fetch v.organization o
            left join fetch v.branch b
            where v.id = :id and o.id = :organizationId
            """)
    Optional<CareerVacancy> findByIdAndOrganizationId(@Param("id") UUID id, @Param("organizationId") UUID organizationId);

    @Query(value = """
            select v from CareerVacancy v
            join v.organization o
            left join v.branch b
            where o.id = :organizationId
              and (:branchId is null or b.id = :branchId)
              and (:status is null or v.status = :status)
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%')))
            """,
            countQuery = """
            select count(v) from CareerVacancy v
            join v.organization o
            left join v.branch b
            where o.id = :organizationId
              and (:branchId is null or b.id = :branchId)
              and (:status is null or v.status = :status)
              and (:q is null or lower(v.title) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<CareerVacancy> searchForOrganization(@Param("organizationId") UUID organizationId,
                                              @Param("branchId") UUID branchId,
                                              @Param("status") CareerVacancyStatus status,
                                              @Param("q") String q,
                                              Pageable pageable);
}






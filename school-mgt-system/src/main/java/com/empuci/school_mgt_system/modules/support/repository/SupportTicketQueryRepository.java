package com.empuci.school_mgt_system.modules.support.repository;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Filtered + paginated ticket search. Authorization scope and filters are part
 * of the SQL WHERE clause, so pagination and totals only ever cover tickets the
 * caller may see. Plain JPA Criteria API, so it does not depend on Spring Data
 * Specification internals.
 */
@Repository
public class SupportTicketQueryRepository {

    @PersistenceContext(unitName = "school")
    private EntityManager em;

    /**
     * Which tickets the caller may see. Platform staff use {@link #platform()}.
     * School users: orgWide = every ticket of the organization;
     * branchId != null = tickets of that branch; ownUserId != null = tickets they opened.
     * Any combination is OR-ed together. No flag set = nothing visible.
     */
    public record Scope(UUID organizationId, boolean orgWide, UUID branchId, UUID ownUserId, boolean platform) {
        public static Scope forPlatform() {
            return new Scope(null, false, null, null, true);
        }

        public static Scope school(UUID organizationId, boolean orgWide, UUID branchId, UUID ownUserId) {
            return new Scope(organizationId, orgWide, branchId, ownUserId, false);
        }
    }

    public record Filters(
            TicketStatus status,
            TicketCategory category,
            TicketPriority priority,
            Instant createdFrom,
            Instant createdTo,
            String search,
            // platform-only filters (ignored for school scopes)
            UUID organizationId,
            UUID branchId,
            UUID assignedTo,
            boolean unassignedOnly
    ) {
        public static Filters none() {
            return new Filters(null, null, null, null, null, null, null, null, null, false);
        }
    }

    public Page<SupportTicket> search(Scope scope, Filters filters, Pageable pageable) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        // ---- data query ----
        CriteriaQuery<SupportTicket> dataQuery = cb.createQuery(SupportTicket.class);
        Root<SupportTicket> root = dataQuery.from(SupportTicket.class);
        dataQuery.select(root).where(predicates(cb, root, scope, filters));
        dataQuery.orderBy(order(cb, root, pageable));

        TypedQuery<SupportTicket> typed = em.createQuery(dataQuery);
        typed.setFirstResult((int) pageable.getOffset());
        typed.setMaxResults(pageable.getPageSize());
        List<SupportTicket> content = typed.getResultList();

        // ---- count query (same predicates) ----
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<SupportTicket> countRoot = countQuery.from(SupportTicket.class);
        countQuery.select(cb.count(countRoot)).where(predicates(cb, countRoot, scope, filters));
        long total = em.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(content, pageable, total);
    }

    private Predicate[] predicates(CriteriaBuilder cb, Root<SupportTicket> t, Scope scope, Filters f) {
        List<Predicate> all = new ArrayList<>();

        // ---- authorization scope ----
        if (!scope.platform()) {
            all.add(cb.equal(t.get("organizationId"), scope.organizationId()));
            if (!scope.orgWide()) {
                List<Predicate> visible = new ArrayList<>();
                if (scope.branchId() != null) {
                    visible.add(cb.equal(t.get("branchId"), scope.branchId()));
                }
                if (scope.ownUserId() != null) {
                    visible.add(cb.equal(t.get("createdBy"), scope.ownUserId()));
                }
                all.add(visible.isEmpty()
                        ? cb.disjunction()
                        : cb.or(visible.toArray(new Predicate[0])));
            }
        } else {
            if (f.organizationId() != null) all.add(cb.equal(t.get("organizationId"), f.organizationId()));
            if (f.branchId() != null) all.add(cb.equal(t.get("branchId"), f.branchId()));
            if (f.unassignedOnly()) {
                all.add(cb.isNull(t.get("assignedTo")));
            } else if (f.assignedTo() != null) {
                all.add(cb.equal(t.get("assignedTo"), f.assignedTo()));
            }
        }

        // ---- shared filters ----
        if (f.status() != null) all.add(cb.equal(t.get("status"), f.status()));
        if (f.category() != null) all.add(cb.equal(t.get("category"), f.category()));
        if (f.priority() != null) all.add(cb.equal(t.get("priority"), f.priority()));
        if (f.createdFrom() != null) all.add(cb.greaterThanOrEqualTo(t.<Instant>get("createdAt"), f.createdFrom()));
        if (f.createdTo() != null) all.add(cb.lessThan(t.<Instant>get("createdAt"), f.createdTo()));

        if (f.search() != null && !f.search().isBlank()) {
            String pattern = "%" + escapeLike(f.search().trim().toLowerCase(Locale.ROOT)) + "%";
            all.add(cb.or(
                    cb.like(cb.lower(t.<String>get("ticketNumber")), pattern, '\\'),
                    cb.like(cb.lower(t.<String>get("subject")), pattern, '\\')
            ));
        }

        return all.toArray(new Predicate[0]);
    }

    /** Only whitelisted properties can be sorted on; ties are broken by id so paging is deterministic. */
    private List<jakarta.persistence.criteria.Order> order(CriteriaBuilder cb, Root<SupportTicket> t, Pageable pageable) {
        List<jakarta.persistence.criteria.Order> orders = new ArrayList<>();
        for (org.springframework.data.domain.Sort.Order o : pageable.getSort()) {
            String property = o.getProperty();
            if (property.equals("createdAt") || property.equals("updatedAt") || property.equals("ticketNumber")) {
                orders.add(o.isAscending() ? cb.asc(t.get(property)) : cb.desc(t.get(property)));
            }
        }
        if (orders.isEmpty()) {
            orders.add(cb.desc(t.get("createdAt")));
        }
        orders.add(cb.desc(t.get("id")));
        return orders;
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

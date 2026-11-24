package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Paged asset search. The tenant + visibility rules are part of the SQL WHERE clause, before paging. */
@Repository
public class AssetQueryRepository {

    @PersistenceContext(unitName = "school")
    private EntityManager em;

    /**
     * @param organizationId always the caller's school
     * @param orgWide        true = every asset of the school; false = school-wide assets + the caller's branch
     * @param branchId       the caller's active branch (used when orgWide is false)
     */
    public record Scope(UUID organizationId, boolean orgWide, UUID branchId) {}

    public record Filters(AssetCategory category, String search) {
        public static Filters none() {
            return new Filters(null, null);
        }
    }

    public Page<Asset> search(Scope scope, Filters filters, Pageable pageable) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        CriteriaQuery<Asset> dataQuery = cb.createQuery(Asset.class);
        Root<Asset> root = dataQuery.from(Asset.class);
        dataQuery.select(root).where(predicates(cb, root, scope, filters)).orderBy(order(cb, root, pageable));

        TypedQuery<Asset> typed = em.createQuery(dataQuery);
        typed.setFirstResult((int) pageable.getOffset());
        typed.setMaxResults(pageable.getPageSize());
        List<Asset> content = typed.getResultList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Asset> countRoot = countQuery.from(Asset.class);
        countQuery.select(cb.count(countRoot)).where(predicates(cb, countRoot, scope, filters));
        long total = em.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(content, pageable, total);
    }

    private Predicate[] predicates(CriteriaBuilder cb, Root<Asset> a, Scope scope, Filters f) {
        List<Predicate> all = new ArrayList<>();

        all.add(cb.equal(a.get("organizationId"), scope.organizationId()));   // tenant isolation, always first

        if (!scope.orgWide()) {
            if (scope.branchId() != null) {
                all.add(cb.or(cb.isNull(a.get("branchId")), cb.equal(a.get("branchId"), scope.branchId())));
            } else {
                all.add(cb.isNull(a.get("branchId")));
            }
        }

        if (f.category() != null) all.add(cb.equal(a.get("category"), f.category()));

        if (f.search() != null && !f.search().isBlank()) {
            String pattern = "%" + f.search().trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            all.add(cb.or(
                    cb.like(cb.lower(a.<String>get("displayName")), pattern, '\\'),
                    cb.like(cb.lower(a.<String>get("originalFilename")), pattern, '\\')));
        }
        return all.toArray(new Predicate[0]);
    }

    private List<Order> order(CriteriaBuilder cb, Root<Asset> a, Pageable pageable) {
        List<Order> orders = new ArrayList<>();
        for (Sort.Order o : pageable.getSort()) {
            String p = o.getProperty();
            if (p.equals("createdAt") || p.equals("displayName") || p.equals("sizeBytes")) {
                orders.add(o.isAscending() ? cb.asc(a.get(p)) : cb.desc(a.get(p)));
            }
        }
        if (orders.isEmpty()) orders.add(cb.desc(a.get("createdAt")));
        orders.add(cb.desc(a.get("id")));
        return orders;
    }
}

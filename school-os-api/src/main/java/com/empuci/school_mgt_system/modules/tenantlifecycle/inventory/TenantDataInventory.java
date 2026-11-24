package com.empuci.school_mgt_system.modules.tenantlifecycle.inventory;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

/**
 * The single source of truth for "what belongs to a school".
 *
 * <p>Instead of a hand-maintained list that silently goes stale when a migration adds a table, the
 * inventory reads the live PostgreSQL catalogue: a tenant table is any table that can reach
 * {@code organizations} through foreign keys. That also gives us the correct insert and delete
 * order for free, so a restore never fights a foreign key and a purge never leaves orphans.</p>
 *
 * <p>Everything here is derived from metadata only; it never looks at tenant rows.</p>
 */
@Slf4j
@Component
public class TenantDataInventory {

    /**
     * Tables that are deliberately not part of a school's data, or that must outlive it.
     * {@code data_subject_requests} is retained by design: the privacy trail stays, with the
     * school/user links nulled by the existing {@code ON DELETE SET NULL} constraints.
     */
    private static final Set<String> RETAINED = Set.of(
            "organizations",
            "permissions",
            "legal_documents",
            "legal_document_versions",
            "legal_settings",
            "data_subject_requests",
            "flyway_schema_history"
    );

    /**
     * Tenant rows that are never exported. They are still purged with the tenant, but an archive
     * must not carry live sessions, password-reset tokens or 2FA secrets. Users re-enrol on restore.
     */
    private static final Set<String> ARCHIVE_EXCLUDED = Set.of(
            "refresh_tokens",
            "password_reset_tokens",
            "user_two_factor_auth",
            "user_two_factor_challenges",
            "user_two_factor_recovery_codes"
    );

    private final DataSource dataSource;

    private volatile Snapshot snapshot;

    public TenantDataInventory(@Qualifier("schoolDataSource") DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public record TablePlan(String table,
                            List<String> columns,
                            List<String> primaryKey,
                            String organizationPredicate) {

        public boolean archived() {
            return !ARCHIVE_EXCLUDED.contains(table);
        }

        /** Binds the org id to every placeholder in the predicate. */
        public void bind(PreparedStatement statement, UUID organizationId) throws SQLException {
            bindPredicate(statement, organizationPredicate, organizationId);
        }
    }

    private record Snapshot(Map<String, TablePlan> plans,
                            List<TablePlan> insertOrder,
                            List<TablePlan> deleteOrder) {
    }

    /** Insert order: parents before children. */
    public List<TablePlan> tablesInInsertOrder() {
        return snapshot().insertOrder();
    }

    /** Delete order: children before parents. */
    public List<TablePlan> tablesInDeleteOrder() {
        return snapshot().deleteOrder();
    }

    public Optional<TablePlan> plan(String table) {
        return Optional.ofNullable(snapshot().plans().get(table));
    }

    public TablePlan require(String table) {
        return plan(table).orElseThrow(() ->
                new IllegalStateException("Table " + table + " is not part of the tenant inventory"));
    }

    public boolean isManaged(String table) {
        return snapshot().plans().containsKey(table);
    }

    public Set<String> archiveExcludedTables() {
        return ARCHIVE_EXCLUDED;
    }

    public Set<String> retainedTables() {
        return RETAINED;
    }

    /** {@code organizations} itself is archived separately so a restore can recreate the row. */
    public String organizationPredicate() {
        return "id = ?";
    }

    public void invalidate() {
        snapshot = null;
    }

    /**
     * Binds the org id to every placeholder in the predicate. Callers use the predicate as the
     * only parameter source (a SELECT or DELETE with a single WHERE clause).
     */
    public static int bindPredicate(PreparedStatement statement, String predicate, UUID organizationId)
            throws SQLException {
        int placeholders = 0;
        for (int i = 0; i < predicate.length(); i++) {
            if (predicate.charAt(i) == '?') placeholders++;
        }
        for (int i = 0; i < placeholders; i++) {
            statement.setObject(i + 1, organizationId);
        }
        return placeholders;
    }

    private Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current != null) return current;
        synchronized (this) {
            if (snapshot == null) {
                snapshot = load();
            }
            return snapshot;
        }
    }

    private Snapshot load() {
        try (Connection connection = dataSource.getConnection()) {
            Map<String, List<String>> columns = loadColumns(connection);
            Map<String, List<String>> primaryKeys = loadPrimaryKeys(connection);
            List<ForeignKey> foreignKeys = loadForeignKeys(connection);

            Set<String> roots = new TreeSet<>();
            for (Map.Entry<String, List<String>> entry : columns.entrySet()) {
                if (RETAINED.contains(entry.getKey())) continue;
                if (entry.getValue().contains("organization_id")) {
                    roots.add(entry.getKey());
                }
            }

            Map<String, List<ForeignKey>> edgesByParent = new HashMap<>();
            for (ForeignKey fk : foreignKeys) {
                if (RETAINED.contains(fk.child())) continue;
                edgesByParent.computeIfAbsent(fk.parent(), k -> new ArrayList<>()).add(fk);
            }

            // Resolve every table reachable from a root. Tables that cannot reach one are global.
            Map<String, String> predicates = new LinkedHashMap<>();
            for (String root : roots) {
                predicates.put(root, "organization_id = ?");
            }
            Deque<String> queue = new ArrayDeque<>(roots);
            while (!queue.isEmpty()) {
                String parent = queue.removeFirst();
                for (ForeignKey fk : edgesByParent.getOrDefault(parent, List.of())) {
                    String child = fk.child();
                    if (predicates.containsKey(child)) continue;
                    if (!columns.containsKey(child)) continue;
                    predicates.put(child,
                            fk.column() + " IN (SELECT id FROM " + parent + " WHERE " + predicates.get(parent) + ")");
                    queue.addLast(child);
                }
            }

            // A reachable table can have several routes (for example both a class section and a
            // student). OR them so a nullable FK on the chosen route cannot hide a row. Tables
            // that carry their own organization_id need no OR at all: the column is authoritative
            // and adding a "parent reached from this table" clause could exclude valid rows.
            Map<String, List<ForeignKey>> edgesByChild = new HashMap<>();
            for (ForeignKey fk : foreignKeys) {
                if (RETAINED.contains(fk.child())) continue;
                edgesByChild.computeIfAbsent(fk.child(), k -> new ArrayList<>()).add(fk);
            }

            // Order the tables first: parents must be evaluated before their children, because a
            // child's predicate embeds its parent's predicate. Relying on the BFS discovery order
            // would under-select rows when a parent is itself reachable by several routes.
            Map<String, TablePlan> rawPlans = new LinkedHashMap<>();
            for (String table : predicates.keySet()) {
                rawPlans.put(table, new TablePlan(
                        table,
                        List.copyOf(columns.getOrDefault(table, List.of())),
                        List.copyOf(primaryKeys.getOrDefault(table, List.of())),
                        predicates.get(table)));
            }
            List<TablePlan> insertOrder = topologicalOrder(rawPlans, foreignKeys);

            Map<String, TablePlan> plans = new LinkedHashMap<>();
            Map<String, String> complete = new HashMap<>();
            for (TablePlan raw : insertOrder) {
                String table = raw.table();
                String predicate;
                if (roots.contains(table)) {
                    predicate = "organization_id = ?";
                } else {
                    List<String> clauses = new ArrayList<>();
                    for (ForeignKey fk : edgesByChild.getOrDefault(table, List.of())) {
                        String parentPredicate = complete.get(fk.parent());
                        if (parentPredicate == null) {
                            TablePlan rawParent = rawPlans.get(fk.parent());
                            if (rawParent == null) continue;
                            parentPredicate = rawParent.organizationPredicate();
                        }
                        clauses.add(fk.column() + " IN (SELECT id FROM " + fk.parent()
                                + " WHERE " + parentPredicate + ")");
                    }
                    predicate = clauses.isEmpty()
                            ? raw.organizationPredicate()
                            : "(" + String.join(" OR ", clauses) + ")";
                }
                complete.put(table, predicate);
                plans.put(table, new TablePlan(table, raw.columns(), raw.primaryKey(), predicate));
            }

            List<TablePlan> deleteOrder = new ArrayList<>(insertOrder);
            Collections.reverse(deleteOrder);

            log.info("Tenant inventory resolved {} tenant tables ({} archived, {} archive-excluded)",
                    plans.size(),
                    plans.values().stream().filter(TablePlan::archived).count(),
                    ARCHIVE_EXCLUDED.size());
            return new Snapshot(Collections.unmodifiableMap(plans),
                    List.copyOf(insertOrder),
                    List.copyOf(deleteOrder));
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not read the tenant data inventory from the school database", e);
        }
    }

    private List<TablePlan> topologicalOrder(Map<String, TablePlan> plans, List<ForeignKey> foreignKeys) {
        Map<String, Integer> indegree = new HashMap<>();
        Map<String, List<String>> children = new HashMap<>();
        for (String table : plans.keySet()) {
            indegree.put(table, 0);
        }
        Set<String> seen = new HashSet<>();
        for (ForeignKey fk : foreignKeys) {
            if (!plans.containsKey(fk.child()) || !plans.containsKey(fk.parent())) continue;
            if (!seen.add(fk.child() + "\u0000" + fk.parent())) continue;
            children.computeIfAbsent(fk.parent(), k -> new ArrayList<>()).add(fk.child());
            indegree.merge(fk.child(), 1, Integer::sum);
        }

        PriorityQueue<String> ready = new PriorityQueue<>();
        indegree.forEach((table, degree) -> {
            if (degree == 0) ready.add(table);
        });

        List<TablePlan> ordered = new ArrayList<>();
        Set<String> emitted = new HashSet<>();
        while (!ready.isEmpty()) {
            String table = ready.poll();
            ordered.add(plans.get(table));
            emitted.add(table);
            for (String child : children.getOrDefault(table, List.of())) {
                if (indegree.merge(child, -1, Integer::sum) == 0) {
                    ready.add(child);
                }
            }
        }

        if (ordered.size() != plans.size()) {
            // A cycle means some rows can only be written with deferred constraints. Keep the
            // deterministic remainder at the end so the operation is still reproducible.
            log.warn("Tenant table graph contains a cycle; {} tables ordered by name",
                    plans.size() - ordered.size());
            plans.keySet().stream()
                    .filter(table -> !emitted.contains(table))
                    .sorted()
                    .map(plans::get)
                    .forEach(ordered::add);
        }
        return ordered;
    }

    private Map<String, List<String>> loadColumns(Connection connection) throws SQLException {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT table_name, column_name FROM information_schema.columns " +
                        "WHERE table_schema = 'public' ORDER BY table_name, ordinal_position");
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                columns.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
            }
        }
        // Keep only real tables (views have no columns here anyway).
        Set<String> tables = new LinkedHashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
                        "WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p')");
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) tables.add(rs.getString(1));
        }
        columns.keySet().retainAll(tables);
        return columns;
    }

    private Map<String, List<String>> loadPrimaryKeys(Connection connection) throws SQLException {
        Map<String, List<String>> keys = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT tc.table_name, kcu.column_name " +
                        "FROM information_schema.table_constraints tc " +
                        "JOIN information_schema.key_column_usage kcu " +
                        "  ON kcu.constraint_name = tc.constraint_name " +
                        " AND kcu.constraint_schema = tc.constraint_schema " +
                        " AND kcu.table_name = tc.table_name " +
                        "WHERE tc.constraint_type = 'PRIMARY KEY' AND tc.table_schema = 'public' " +
                        "ORDER BY tc.table_name, kcu.ordinal_position");
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                keys.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
            }
        }
        return keys;
    }

    private List<ForeignKey> loadForeignKeys(Connection connection) throws SQLException {
        List<ForeignKey> edges = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT c.conrelid::regclass::text, a.attname, c.confrelid::regclass::text " +
                        "FROM pg_constraint c " +
                        "JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1] " +
                        "JOIN pg_attribute pa ON pa.attrelid = c.confrelid AND pa.attnum = c.confkey[1] " +
                        "WHERE c.contype = 'f' AND c.connamespace = 'public'::regnamespace " +
                        "  AND array_length(c.conkey, 1) = 1 AND array_length(c.confkey, 1) = 1 " +
                        "  AND pa.attname = 'id'");
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                String child = rs.getString(1);
                String parent = rs.getString(3);
                if (child == null || parent == null) continue;
                if (child.contains(".") || parent.contains(".")) continue; // not in public
                edges.add(new ForeignKey(child, rs.getString(2), parent));
            }
        }
        return edges;
    }

    private record ForeignKey(String child, String column, String parent) {
    }
}

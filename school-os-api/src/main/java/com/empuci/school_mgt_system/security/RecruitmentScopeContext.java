package com.empuci.school_mgt_system.security;

/**
 * Explicit recruitment scope for a request.
 *
 * <p>Recruitment operations must never infer school-wide authority merely from a
 * missing {@code X-Active-Branch} header. Callers that want to work across campuses
 * must select {@link #ALL_CAMPUSES} explicitly; the backend still checks the
 * {@code CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES} permission before allowing it.</p>
 */
public final class RecruitmentScopeContext {

    public static final String CURRENT_BRANCH = "CURRENT_BRANCH";
    public static final String ALL_CAMPUSES = "ALL_CAMPUSES";

    private static final ThreadLocal<String> currentScope = new ThreadLocal<>();

    private RecruitmentScopeContext() {
    }

    public static void set(String scope) {
        if (scope == null) {
            currentScope.remove();
            return;
        }
        currentScope.set(scope);
    }

    public static String get() {
        String scope = currentScope.get();
        return scope == null ? CURRENT_BRANCH : scope;
    }

    public static boolean isAllCampuses() {
        return ALL_CAMPUSES.equals(get());
    }

    public static void clear() {
        currentScope.remove();
    }
}

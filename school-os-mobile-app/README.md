# SchoolOS Phase 3.2 — Students Directory

The eight Kotlin files match the package tree already created by your PowerShell scaffold. They deliberately do not replace working login/dashboard/security code.

## Install on Windows

1. Extract `schoolos_students_phase3_2.zip` at your project root (the folder containing `shared/build.gradle.kts`). Merge files and replace only the **eight Students-module placeholder files**. Leave your other files unchanged.
2. Register `StudentApi`, `StudentRepository`, and `StudentsViewModel` in `di/AppModule.kt`:
   ```kotlin
   import com.empuci.schoolmgt.feature.students.data.StudentApi
   import com.empuci.schoolmgt.feature.students.data.StudentRepositoryImpl
   import com.empuci.schoolmgt.feature.students.domain.StudentRepository
   import com.empuci.schoolmgt.feature.students.presentation.StudentsViewModel

   // Inside val appModule = module { ... }:
   single { StudentApi(schoolApi = get()) }
   single<StudentRepository> { StudentRepositoryImpl(api = get()) }
   viewModel { StudentsViewModel(repository = get(), sessionManager = get()) }
   ```
3. Wire the existing dashboard Students tile to `StudentsRoute` using the patches below. No changes to login or JWT token storage are needed.

## DashboardScreen.kt wiring (small manual patch)

At top:
```kotlin
import com.empuci.schoolmgt.feature.students.presentation.StudentsRoute
```

In `DashboardRoute(session: UserSession)` add state:
```kotlin
var studentsOpen by remember { mutableStateOf(false) }
```
Replace the existing single `SchoolDashboard(...)` call with:
```kotlin
if (studentsOpen) {
    StudentsRoute(onBack = { studentsOpen = false })
} else {
    SchoolDashboard(
        session = session,
        activeBranchId = activeBranchId,
        onSelectBranch = manager::selectBranch,
        onLogout = ::logoutFromServer,
        loggingOut = loggingOut,
        onOpenStudents = { studentsOpen = true }
    )
}
```

Extend `SchoolDashboard` function parameters with:
```kotlin
onOpenStudents: () -> Unit
```
Forward `onOpenStudents = onOpenStudents` in the `HomeContent(...)` call, and add `onOpenStudents: () -> Unit` to `HomeContent` parameters.

Replace the current `ModuleTile(item, Modifier.weight(1f))` with:
```kotlin
ModuleTile(
    module = item,
    modifier = Modifier.weight(1f),
    onClick = if (item.permission == "STUDENT_VIEW") onOpenStudents else null
)
```

Replace the `ModuleTile` signature:
```kotlin
private fun ModuleTile(module: ModuleEntry, modifier: Modifier, onClick: (() -> Unit)? = null)
```
And its `Card(modifier = modifier, ...)` with:
```kotlin
Card(
    onClick = { onClick?.invoke() },
    enabled = onClick != null,
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
)
```
If your Material3 version complains about `Card(enabled=...)`, use `Card(modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier, ...)` and import `androidx.compose.foundation.clickable`.

Also change `Text("Screen coming soon", ...)` inside ModuleTile to:
```kotlin
Text(if (onClick == null) "Screen coming soon" else "Open module", fontSize = 10.sp, color = Blue)
```

## Important route contract check

Your controller only provides `@RequestMapping("/students")`. The shared `AuthenticatedSchoolApiClient` constructs `/{schoolSlug}/api/v1/students` using the already-verified authentication prefix; that **does not prove** the student controller is actually exposed there. Confirm actual servlet/reverse-proxy mappings. If the app reports HTTP 404, this is the first issue to check.

## Active branch behavior

The Students directory intentionally uses `SchoolRequestScope.ACTIVE_BRANCH`; it requires a selected branch and sends `X-Active-Branch`. From dashboard Home, select a branch first, then open Students. This is deliberately fail-closed to avoid accidentally requesting an organization-wide directory. Users with only ORGANIZATION assignments will need the verified school-user branch discovery endpoint before they can select a branch. We have not invented that endpoint.

## Security and backend checks

- `@PreAuthorize` checks `STUDENT_VIEW`; the service obtains CLASS_SECTION and STUDENT resource sets. Verify `StudentSpecification.buildDynamicQuery(...)` applies organization, branch, and *both* resource sets correctly. An empty restricted set must never be treated as unrestricted.
- Do not combine permission from one assignment with scope from another to manufacture an entitlement. The backend is the final authority.
- Student row opens a view of the fields already returned in `Page<StudentProfile>`. A dedicated `GET /students/{id}` can be implemented only after validating its resource check and route.
- `403`: show access denied; no logout. `401`: shared client attempts refresh; invalid refresh signs out.
- Search query names match the provided `StudentSearchCriteria` record; omit null filters. `branchId` parameter is intentionally omitted because selected context is sent as a header. Do not use it as a substitute for server-side branch validation.
- Spring Data Page JSON is assumed to have `content`, `number`, `totalPages`, `totalElements`. Check actual response; some Spring versions serialize a different Page shape.

## Test checklist

- Pick an explicitly assigned branch and open Students; see actual results or an empty state.
- Search by name/admission number, filter ACTIVE, load more.
- Try user without `STUDENT_VIEW` (module hidden) and forbidden direct request (HTTP 403).
- Try a teacher restricted to one CLASS_SECTION; verify no other class students appear.
- Check cross-tenant and cross-branch requests cannot return data. Verify using server integration tests, not just the app.

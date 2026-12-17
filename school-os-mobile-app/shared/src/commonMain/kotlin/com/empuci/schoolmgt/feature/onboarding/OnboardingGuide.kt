package com.empuci.schoolmgt.feature.onboarding

import com.empuci.schoolmgt.core.security.EndpointAccess

enum class GuidePhase(val title: String, val blurb: String) {
    FOUNDATION("1 · Foundation", "Your campus and the school calendar"),
    STRUCTURE("2 · Classes and subjects", "Who is taught what, and where"),
    PEOPLE("3 · People and access", "Roles, staff and what each person may do"),
    RUNNING("4 · Run the school", "Students, grading, fees and your brand")
}

/**
 * One step of the first-time setup. [target] is the app module that opens when the person taps the step's button.
 * [needs] lists steps that must be finished (or skipped) first, mirroring what the backend really requires.
 */
data class GuideStep(
    val id: String, val phase: GuidePhase, val title: String, val summary: String, val why: String,
    val how: List<String>, val tips: List<String> = emptyList(),
    val target: String, val targetLabel: String,
    val needs: List<String> = emptyList(), val optional: Boolean = false,
    /** False when the app cannot tell from the server whether this step is done; the person confirms it. */
    val autoDetect: Boolean = true
)

val GUIDE_STEPS: List<GuideStep> = listOf(
    GuideStep("campus", GuidePhase.FOUNDATION, "Create your campus",
        "Everything in a school lives inside a campus.",
        "Classes, students, attendance, scores and fees all belong to a campus. A new school starts without one, so this comes first.",
        listOf("Open Campuses and tap the add button.", "Enter the campus name, address and contact details.", "Save, then pick the new campus on Home so the rest of the app works inside it."),
        listOf("One campus is enough to start. You can add more later from the same screen."),
        "CAMPUSES_MODULE", "Open Campuses"),
    GuideStep("session", GuidePhase.FOUNDATION, "Create the academic session",
        "The school year, for example 2026/2027.",
        "Terms, class sections, fees and results all hang off a session, so nothing else can be set up until one exists.",
        listOf("Open Academic calendar and create a new session.", "Name it (for example 2026/2027) and set the start and end dates.", "Activate it so it becomes the current session."),
        listOf("Use the real start and end dates of the school year; they cannot overlap another session."),
        "ACADEMIC_SESSION_VIEW", "Open Academic calendar", needs = listOf("campus")),
    GuideStep("terms", GuidePhase.FOUNDATION, "Add the terms",
        "First, second and third term with their dates.",
        "Students are enrolled into a term, scores are recorded per term, and report cards are produced per term.",
        listOf("Open your session in Academic calendar.", "Add each term with its name and start and end dates.", "Set the term that is running now to Active."),
        listOf("Create all three terms now so teachers can plan ahead.", "Only an Active term lets you enroll students and enter scores."),
        "ACADEMIC_SESSION_VIEW", "Open Academic calendar", needs = listOf("session")),
    GuideStep("classes", GuidePhase.STRUCTURE, "Add your classes",
        "For example JSS 1, JSS 2, SS 1.",
        "A class is the level students move through. Sections (arms) and subjects are attached to classes.",
        listOf("Open Academic setup, then Classes.", "Add each class with a clear name and its order (JSS 1 before JSS 2).", "Save and repeat until every level is listed."),
        listOf("Name the level, not the arm: add \"JSS 1\" here and \"JSS 1 A\" in the next steps."),
        "CLASS_SECTION_VIEW", "Open Academic setup", needs = listOf("campus")),
    GuideStep("subjects", GuidePhase.STRUCTURE, "Add your subjects",
        "Mathematics, English, Basic Science and so on.",
        "Subjects are what teachers score and what appears on report cards.",
        listOf("Open Academic setup, then Subjects.", "Add each subject with a short unique code (MTH, ENG) and its name.", "Save and repeat for every subject you teach."),
        listOf("Keep codes short and consistent; they appear on score sheets."),
        "CLASS_SECTION_VIEW", "Open Academic setup", needs = listOf("campus")),
    GuideStep("sections", GuidePhase.STRUCTURE, "Create class sections",
        "The actual groups of students, such as JSS 1 A.",
        "Students are enrolled into a section, attendance is taken per section, and each section belongs to one campus and one session.",
        listOf("Open Academic setup, then Class sections.", "Choose the class and the session, then name the section (for example A) and set its capacity.", "Repeat for every group of students."),
        listOf("Make sure the right campus is selected on Home before you create sections."),
        "CLASS_SECTION_VIEW", "Open Academic setup", needs = listOf("session", "classes")),
    GuideStep("section_subjects", GuidePhase.STRUCTURE, "Assign subjects to sections",
        "Say which subjects each section is taught, and by whom.",
        "Teachers can only record scores and attendance for the subjects and sections they are assigned to.",
        listOf("Open a section in Academic setup.", "Choose Teaching assignments.", "Add the subjects for that section and pick the teacher for each (you can come back after adding staff)."),
        listOf("It is fine to assign subjects first and teachers later."),
        "CLASS_SECTION_VIEW", "Open Academic setup", needs = listOf("sections", "subjects")),
    GuideStep("roles", GuidePhase.PEOPLE, "Create roles",
        "A role is a bundle of permissions, like Teacher or Accountant.",
        "Roles decide what each person can see and do. Nobody except the owner can use the app until they hold a role.",
        listOf("Use the starter roles below to create Teacher, Registrar, Accountant, Librarian and Exams officer in one tap.", "Or open Users and access, go to Roles, and build your own by ticking permissions.", "Review each role's permissions before assigning it."),
        listOf("You can change a role's permissions at any time; people with the role are updated automatically.", "Keep the owner role for the proprietor only."),
        "MANAGE_ACCESS", "Open Users and access", needs = listOf("campus")),
    GuideStep("staff", GuidePhase.PEOPLE, "Add your staff",
        "Create accounts for teachers and office staff.",
        "Each person signs in with their own account, so every action is traced to the right person.",
        listOf("Open Staff and tap Add staff.", "Enter their name and email and set a first password.", "Share the email and password with them securely; they should change it after signing in."),
        listOf("You can add many staff now and give them roles in the next step."),
        "STAFF_VIEW", "Open Staff", needs = listOf("roles")),
    GuideStep("assign_roles", GuidePhase.PEOPLE, "Give staff their roles",
        "Choose what each person is allowed to do.",
        "A new account can sign in but sees nothing until it has a role.",
        listOf("Open a staff member in Staff and choose Assign role.", "Pick the role and decide the scope: the whole school or just this campus.", "For teachers, limit the role to their classes and subjects when asked."),
        listOf("Check My access on their account afterwards to see exactly what they can do."),
        "STAFF_VIEW", "Open Staff", needs = listOf("staff")),
    GuideStep("students", GuidePhase.RUNNING, "Enroll your students",
        "Add students one by one or import a spreadsheet.",
        "Attendance, scores, fees and report cards all need students in a section.",
        listOf("Open Students and tap Enroll student, or use the bulk import icon for a spreadsheet.", "Choose the session, section and term, then enter the student's details.", "Check the list shows your students."),
        listOf("For many students, download the template from Bulk enrollment, fill it in and upload it."),
        "STUDENT_VIEW", "Open Students", needs = listOf("sections", "terms")),
    GuideStep("assessments", GuidePhase.RUNNING, "Set up assessments",
        "Define test, assignment and exam scores and their weights.",
        "Teachers cannot enter scores until the assessments for a class, subject and term are defined.",
        listOf("Open Assessments and choose Assessment setup.", "Create the score items (for example CA 1, CA 2, Exam) with their maximum scores.", "Make sure the weights add up to 100%."),
        listOf("Lock a setup once scoring starts so the weights cannot change mid-term."),
        "ASSESSMENT_VIEW", "Open Assessments", needs = listOf("section_subjects", "terms"), autoDetect = false),
    GuideStep("fees", GuidePhase.RUNNING, "Set your school fees",
        "Create fee structures, then generate bills.",
        "Fee structures say what each class owes; bills are then created for students.",
        listOf("Open School fees and finance, then Fee structures.", "Add the fees for each class for the current session.", "Generate bills for your students when you are ready."),
        listOf("You can skip this and set up fees later."),
        "FINANCE_MODULE", "Open School fees", needs = listOf("students"), optional = true),
    GuideStep("parents", GuidePhase.RUNNING, "Link parents to their children",
        "Let parents see their child's results and notices.",
        "Parents only see children they are linked to.",
        listOf("Open Parents and children.", "Find or create the parent account.", "Link each child and say how they are related."),
        listOf("Do this after your students are enrolled."),
        "PARENT_VIEW", "Open Parents", needs = listOf("students"), optional = true, autoDetect = false),
    GuideStep("branding", GuidePhase.RUNNING, "Make it yours",
        "Add your logo and school colors.",
        "Your logo and colors appear across the app and your website.",
        listOf("Open School settings and set your theme colors.", "Open Files and school logo and upload your logo, then choose Use as school logo."),
        listOf("The colors you save here also apply on the website."),
        "SETTINGS_MODULE", "Open School settings", optional = true)
)

fun guideStep(id: String): GuideStep? = GUIDE_STEPS.firstOrNull { it.id == id }

/**
 * A ready-made role. The permission list is not typed by hand: it is computed from the operations the role must be
 * able to perform, using the backend's real requirements, so no role is created that quietly lacks a prerequisite.
 */
data class StarterRole(
    val name: String,
    val description: String,
    val operations: List<Pair<String, String>>,
    private val permissionOverride: List<String>? = null
) {
    fun permissionCodes(): List<String> {
        permissionOverride?.let { return it }
        val codes = linkedSetOf<String>()
        operations.forEach { (method, path) ->
            val rule = EndpointAccess.rule(method, path) ?: return@forEach
            codes += rule.all
            if (rule.any.isNotEmpty() && rule.any.none { it in codes }) codes += rule.any.first()
        }
        return codes.toList()
    }
}

private val TEACHER_CANONICAL_PERMISSION_CODES = listOf(
    "DASHBOARD_VIEW",
    "ACADEMIC_SESSION_VIEW",
    "TERM_VIEW",
    "CLASS_VIEW",
    "CLASS_SECTION_VIEW",
    "SUBJECT_VIEW",
    "STUDENT_VIEW",
    "ATTENDANCE_VIEW",
    "ATTENDANCE_MARK",
    "ATTENDANCE_UPDATE",
    "ASSESSMENT_VIEW",
    "ASSESSMENT_SCHEDULE_VIEW",
    "SCORE_VIEW",
    "SCORE_CREATE",
    "SCORE_UPDATE",
    "SCORE_SUBMIT",
    "ASSIGNMENT_VIEW",
    "ASSIGNMENT_CREATE",
    "ASSIGNMENT_UPDATE",
    "ASSIGNMENT_PUBLISH",
    "ASSIGNMENT_TRACK",
    "ASSIGNMENT_SCORE",
    "TIMETABLE_VIEW",
    "ANNOUNCEMENT_VIEW",
    "MESSAGE_VIEW",
    "MESSAGE_SEND",
    "NOTIFICATION_VIEW",
    "RESULT_VIEW",
    "ASSET_UPLOAD",
    "ASSET_VIEW"
)

val STARTER_ROLES: List<StarterRole> = listOf(
    StarterRole("Teacher", "Takes attendance, enters scores and views report cards for assigned classes.", listOf(
        "GET" to "/students", "POST" to "/attendance/sync", "GET" to "/attendance/student/{studentId}",
        "GET" to "/grading/scores/subject", "POST" to "/grading/scores/subject/batch", "POST" to "/grading/scores/{id}/submit",
        "GET" to "/grading/assessments", "GET" to "/academics/class-sections", "GET" to "/academic-sessions",
        "GET" to "/communication/announcements", "GET" to "/notifications",
        "PATCH" to "/notifications/{notificationId}/read", "GET" to "/report-card/results/staff/student/{studentId}/term/{termId}"),
        permissionOverride = TEACHER_CANONICAL_PERMISSION_CODES),
    StarterRole("Registrar", "Enrolls and manages students and links parents.", listOf(
        "GET" to "/students", "POST" to "/students", "PUT" to "/students/{studentId}", "GET" to "/students/{studentId}",
        "POST" to "/students/upload/bulk", "GET" to "/students/templates/download", "GET" to "/students/{studentId}/enrollment-history",
        "POST" to "/students/{studentId}/transfer", "GET" to "/academics/classes", "GET" to "/academics/class-sections",
        "GET" to "/academic-sessions", "POST" to "/parents/map-student", "GET" to "/users/branch/parents", "GET" to "/parents/{parentId}/students")),
    StarterRole("Accountant", "Manages fee structures, bills, payments and financial reports.", listOf(
        "GET" to "/finance/bills", "POST" to "/finance/bills/generate-mass", "GET" to "/fee-structures", "POST" to "/fee-structures",
        "PATCH" to "/fee-structures/{feeId}", "GET" to "/finance/transactions", "POST" to "/finance/payments", "GET" to "/finance/reports",
        "GET" to "/finance/transactions/{transactionId}/receipt", "POST" to "/finance/transactions/{transactionId}/receipt",
        "GET" to "/finance/transactions/{transactionId}/receipt/print", "GET" to "/students", "GET" to "/academic-sessions", "GET" to "/academics/classes")),
    StarterRole("Librarian", "Manages books and loans.", listOf(
        "GET" to "/library/books", "POST" to "/library/books", "PUT" to "/library/books/{id}", "POST" to "/library/books/{id}/issue",
        "POST" to "/library/loans/{id}/return", "POST" to "/library/books/{id}/archive", "GET" to "/library/loans", "GET" to "/library/reports",
        "GET" to "/students", "GET" to "/staff")),
    StarterRole("Exams officer", "Sets up assessments, reviews scores and produces report cards.", listOf(
        "GET" to "/grading/assessments", "POST" to "/grading/assessments", "PATCH" to "/assessment-configs/{configId}",
        "POST" to "/assessment-configs/{configId}/lock", "POST" to "/assessment-configs/{configId}/unlock", "GET" to "/grading/scores/subject",
        "PUT" to "/grading/scores/override", "POST" to "/report-card/results/generate", "POST" to "/report-card/results/finalize",
        "GET" to "/report-card/results/staff/student/{studentId}/term/{termId}", "GET" to "/grade-scales", "POST" to "/grade-scales",
        "GET" to "/academics/class-sections", "GET" to "/academics/subjects", "GET" to "/academics/classes", "GET" to "/academic-sessions", "GET" to "/students"))
)

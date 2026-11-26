import type { PermissionCode } from '@/lib/permissions/codes'
import type { Rule } from '@/lib/permissions/use-permissions'

/**
 * The first-time setup guide. Pure data and rules, no React, so the order, the wording and the
 * "is this step done?" logic can be tested on their own.
 *
 * Every step points at a real screen, names the real buttons on it, and says what to do in order.
 * A step counts as done when the school's own data shows it (a session exists, a role has permissions...).
 * Steps that cannot be detected from a list are marked by the person ("I've done this").
 */

export type StepId =
  | 'branch' | 'organization'
  | 'session' | 'terms'
  | 'classes' | 'sections' | 'subjects'
  | 'role' | 'staff' | 'assign' | 'verify'
  | 'curriculum' | 'grades' | 'assessments'
  | 'students' | 'fees' | 'calendar'
  | 'timetable' | 'attendance' | 'reportCards' | 'news'

export type GroupId = 'start' | 'calendar' | 'structure' | 'people' | 'teaching' | 'learners' | 'communication' | 'finish'

export interface GuideGroup { id: GroupId; title: string; blurb: string }

export interface RoleBundle { name: string; for: string; codes: PermissionCode[] }

export interface GuideStep {
  id: StepId
  group: GroupId
  title: string
  /** one line shown in lists */
  summary: string
  /** why this matters, in plain words */
  why: string
  /** what to do, in order, using the names on screen */
  how: string[]
  /** a tip that saves a mistake */
  tip?: string
  /** screen path under the school address, '' is the dashboard */
  path: string
  /** the exact label of the main button on that screen; the guide points at it */
  target?: string
  /** what the person needs to be allowed to do for this step to be theirs to do */
  rule: Rule
  /** steps that should come first; only used to explain why something may not work yet */
  after?: StepId[]
  optional?: boolean
  /** cannot be detected from a list, so the person marks it done */
  manual?: boolean
  bundles?: RoleBundle[]
}

export const GROUPS: GuideGroup[] = [
  { id: 'start', title: 'Start here', blurb: 'A branch to work in, then your school details. Two quick checks before the rest.' },
  { id: 'calendar', title: 'Your school year', blurb: 'The year and its terms. Almost everything else hangs on these.' },
  { id: 'structure', title: 'Classes and subjects', blurb: 'What your school teaches and where.' },
  { id: 'people', title: 'People and access', blurb: 'Create roles, add staff, and decide who can do what.' },
  { id: 'teaching', title: 'Teaching setup', blurb: 'Who teaches what, and how scores turn into grades.' },
  { id: 'learners', title: 'Students and fees', blurb: 'Bring in your students and set what they pay.' },
  { id: 'communication', title: 'Talk to your school', blurb: 'News and messages that reach parents and staff.' },
  { id: 'finish', title: 'Make it yours', blurb: 'Your name, logo and look.' },
]

const all = (...codes: PermissionCode[]): Rule => ({ all: codes })

/** Starting points for roles. Each code is checked against the catalogue by a test. People can tick more or fewer. */
export const ROLE_BUNDLES: RoleBundle[] = [
  {
    name: 'Class teacher',
    for: 'Takes attendance and enters scores for their own classes.',
    codes: ['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'SUBJECT_VIEW', 'STUDENT_VIEW', 'ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ASSESSMENT_VIEW', 'SCORE_VIEW', 'SCORE_CREATE', 'SCORE_SUBMIT', 'CALENDAR_VIEW', 'ANNOUNCEMENT_VIEW'],
  },
  {
    name: 'Bursar',
    for: 'Sets fees, records payments and prints receipts.',
    codes: ['STUDENT_VIEW', 'FEE_STRUCTURE_VIEW', 'FEE_VIEW', 'PAYMENT_VIEW', 'PAYMENT_RECORD', 'RECEIPT_VIEW', 'FINANCIAL_REPORT_VIEW'],
  },
  {
    name: 'Admissions officer',
    for: 'Enrolls students and links parents.',
    codes: ['CLASS_VIEW', 'CLASS_SECTION_VIEW', 'STUDENT_VIEW', 'STUDENT_CREATE', 'STUDENT_UPDATE', 'USER_VIEW', 'PARENT_VIEW', 'PARENT_CREATE'],
  },
]

export const STEPS: GuideStep[] = [
  {
    id: 'branch', group: 'start', title: 'Create your first branch',
    summary: 'One campus where your staff, students and classes live.',
    why: 'School OS needs a branch before most screens have anywhere to put their data. Create one first, then everything else has a home.',
    how: [
      'Open Branches in the Administration menu.',
      'Click Add branch.',
      'Give it a name such as Main, and a short code if you use one.',
      'Click Add branch. It becomes your active branch, shown at the top of the page.',
    ],
    tip: 'You can add more campuses later from the same page. One is enough to begin.',
    path: '/admin/branches', target: 'Add branch',
    rule: all('BRANCH_VIEW', 'BRANCH_CREATE'),
  },
  {
    id: 'organization', group: 'start', title: 'Check your organization settings', optional: true, manual: true,
    summary: 'Your school name, logo and regional settings in one place.',
    why: 'These details appear on report cards and messages, so a few minutes here saves correcting them later.',
    how: [
      'Open Organization settings in the Administration menu.',
      'On School details, check the school name and contact details.',
      'Open Appearance to choose your colours and see the preview.',
      'Open Names & documents for the name and logo shown on report cards.',
    ],
    tip: 'Nothing here blocks the other steps. Come back whenever you like.',
    path: '/admin/organization', target: 'School details',
    rule: { any: ['SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW'] },
  },
  {
    id: 'session', group: 'calendar', title: 'Create your academic session',
    summary: 'The school year, such as 2026/2027.',
    why: 'Terms, classes, fees and results all belong to a session, so this comes first.',
    how: [
      'Click New session.',
      'Name it the way people say it, for example 2026/2027, and set when it starts and ends.',
      'Click Create session.',
      'Open the ⋯ menu beside it and choose Make current, so what you add next lands in this year.',
    ],
    tip: 'Only one session is current at a time. You can change it when the next year starts.',
    path: '/academics/sessions', target: 'New session',
    rule: all('ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_CREATE'),
  },
  {
    id: 'terms', group: 'calendar', title: 'Add the terms',
    summary: 'First, second and third term, with their dates.',
    why: 'Scores, report cards and bills are produced per term.',
    how: [
      'Pick your session in the list on this page.',
      'Click Add term.',
      'Give it a name such as First Term, an order (1, 2, 3) and dates that fall inside the session.',
      'Click Add term, then repeat for each term.',
    ],
    tip: 'Most schools have three terms. Keep the dates inside the session or the form will refuse them.',
    path: '/academics/sessions', target: 'Add term', after: ['session'],
    rule: all('ACADEMIC_SESSION_VIEW', 'TERM_VIEW', 'TERM_CREATE'),
  },
  {
    id: 'classes', group: 'structure', title: 'Create your classes',
    summary: 'JSS 1, Primary 3, Nursery 2 and so on.',
    why: 'Classes group your students by level. Sections (like JSS 1 A) come next.',
    how: [
      'Click New class.',
      'Give it a name such as JSS 1, choose its level, and set its order so classes sort from youngest to oldest.',
      'Click Create class, then repeat for each class you run.',
    ],
    path: '/academics/classes', target: 'New class',
    rule: all('CLASS_VIEW', 'CLASS_CREATE'),
  },
  {
    id: 'sections', group: 'structure', title: 'Add sections to each class',
    summary: 'The groups students actually sit in, such as JSS 1 A.',
    why: 'Students, attendance and scores are tied to a section in a session.',
    how: [
      'Open the Sections tab, then click New section.',
      'Choose the class and the session, name the section (A, B, Gold...) and set its capacity.',
      'You can leave the class teacher empty for now. You will add staff in a later step.',
      'Click Create section.',
    ],
    tip: 'A class with one group of students still needs one section.',
    path: '/academics/classes', target: 'New section', after: ['classes', 'session'],
    rule: all('CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CLASS_SECTION_CREATE', 'CLASS_CREATE'),
  },
  {
    id: 'subjects', group: 'structure', title: 'Add your subjects',
    summary: 'Mathematics, English, Basic Science...',
    why: 'Subjects are what teachers are assigned to and what scores are entered against.',
    how: [
      'Click New subject.',
      'Enter the subject name and a short code such as MTH.',
      'Click Create subject, then repeat for each subject. You decide which classes take which subject later.',
    ],
    path: '/academics/subjects', target: 'New subject',
    rule: all('CLASS_VIEW', 'SUBJECT_VIEW', 'SUBJECT_CREATE', 'CLASS_CREATE'),
  },
  {
    id: 'role', group: 'people', title: 'Create a role and choose its permissions',
    summary: 'A role is a named set of permissions, such as Class teacher.',
    why: 'Nobody can do anything until a role gives them permission. Roles are how you control who sees and changes what.',
    how: [
      'Click New role.',
      'Name it for the job, for example Class teacher, and add a short description.',
      'Tick the permissions that job needs. Tick a whole area with its box, or search for one permission.',
      'Click Create role.',
    ],
    tip: 'Start small. It is easy to add a permission later and awkward to explain a permission someone should not have. The ideas below are starting points.',
    path: '/admin/roles', target: 'New role',
    rule: all('ROLE_VIEW', 'ROLE_CREATE'),
    bundles: ROLE_BUNDLES,
  },
  {
    id: 'staff', group: 'people', title: 'Add a staff member',
    summary: 'Create the account for a teacher or other staff.',
    why: 'Every person signs in with their own account, so what they do is traceable to them.',
    how: [
      'Click Add staff member.',
      'Enter their first name, last name, email and phone, and set a temporary password.',
      'Click Add staff member, then copy the password that is shown. It is displayed once, so share it with them safely.',
    ],
    tip: 'Ask them to change the password the first time they sign in.',
    path: '/staff', target: 'Add staff member',
    rule: all('STAFF_VIEW', 'STAFF_CREATE'),
  },
  {
    id: 'assign', group: 'people', title: 'Give them a role',
    summary: 'Link the person to the role you made.',
    why: 'This is the moment the permissions take effect. The role only counts once someone holds it.',
    how: [
      'On the Staff page, open the ⋯ menu on the person and choose Assign a role.',
      'Choose the role, then choose where it applies: One branch, or Whole school.',
      'Click Assign role. The Roles column shows it straight away.',
    ],
    tip: 'Choose One branch for staff who work at a single campus. Whole school is for people who work across campuses.',
    path: '/staff', after: ['role', 'staff'],
    rule: all('STAFF_VIEW', 'STAFF_ASSIGN_ROLE', 'ROLE_VIEW'),
  },
  {
    id: 'verify', group: 'people', title: 'Check what they can see', optional: true, manual: true,
    summary: 'Confirm the role gives exactly the access you meant.',
    why: 'A quick check now is cheaper than a confused teacher on Monday morning.',
    how: [
      'Open the ⋯ menu on the person and choose See full access to read their permissions in plain words.',
      'Optional: sign in as them in a private window. They should see only the menu items their role allows.',
      'If something is missing or too much, change the role on the Roles & permissions page and check again.',
    ],
    path: '/staff', after: ['assign'],
    rule: all('STAFF_VIEW', 'USER_VIEW'),
  },
  {
    id: 'curriculum', group: 'teaching', title: 'Assign subjects and teachers to sections', manual: true,
    summary: 'Say who teaches which subject in which section.',
    why: 'This decides who can enter scores and take attendance for each class.',
    how: [
      'Open the Sections tab, open the ⋯ menu on a section and choose Subjects & teachers.',
      'Click Add a subject, choose the subject and the teacher, then Add subject.',
      'Repeat for each subject in that section, then for the next section.',
      'To name a class teacher, choose Edit section from the same menu.',
    ],
    tip: 'Teachers appear in the list only after they have been added as staff.',
    path: '/academics/classes', target: 'Sections', after: ['sections', 'subjects', 'staff'],
    rule: all('CLASS_VIEW', 'CLASS_SECTION_VIEW', 'CURRICULUM_VIEW', 'CURRICULUM_MANAGE', 'CLASS_CREATE'),
  },
  {
    id: 'grades', group: 'teaching', title: 'Set your grade scale',
    summary: 'A to F ranges, so scores become grades.',
    why: 'Report cards turn a total score into a grade and a remark using this scale.',
    how: [
      'Open the Grade scale tab, then click Add grade.',
      'Enter the grade (A), the score range it covers (From % and To %), and a name for it such as Excellent.',
      'Repeat until every score from 0 to 100 is covered. The page warns you about any gaps.',
    ],
    path: '/grading', target: 'Add grade',
    rule: all('GRADE_SCALE_VIEW', 'GRADE_SCALE_MANAGE'),
  },
  {
    id: 'assessments', group: 'teaching', title: 'Set up assessments', optional: true, manual: true,
    summary: 'Continuous assessment and exam, with their weights.',
    why: 'Teachers enter scores against these. The weights decide how the total is worked out.',
    how: [
      'Open the Assessment setup tab and choose a term.',
      'Click Set up assessments, then add each assessment (for example CA 1, CA 2, Exam) with its maximum score.',
      'Check that the maximum scores add up to 100, then lock them when you are happy.',
    ],
    path: '/grading', target: 'Set up assessments', after: ['terms', 'classes'],
    rule: all('ASSESSMENT_VIEW', 'ASSESSMENT_CONFIG_MANAGE'),
  },
  {
    id: 'students', group: 'learners', title: 'Enroll your students',
    summary: 'Add students one by one, or upload a spreadsheet.',
    why: 'Attendance, scores, bills and report cards are all about students.',
    how: [
      'Click Enroll student.',
      'Fill in their details, then choose their Class section, Session and Term.',
      'For many students at once, use the bulk upload on the same page and start from its template.',
    ],
    tip: 'Add sections first, because every student needs one.',
    path: '/students', target: 'Enroll student', after: ['sections'],
    rule: all('STUDENT_VIEW', 'STUDENT_CREATE'),
  },
  {
    id: 'fees', group: 'learners', title: 'Add your fees', optional: true, manual: true,
    summary: 'What each class pays in the current session.',
    why: 'Bills are produced from these, so parents see what is owed and can pay.',
    how: [
      'Click Add fee.',
      'Name it (Tuition), set the Amount, and choose what it Applies to.',
      'Repeat for each fee. Bills can then be created from the Bills page.',
    ],
    path: '/finance/fees', target: 'Add fee', after: ['session', 'classes'],
    rule: all('FEE_STRUCTURE_VIEW', 'FEE_STRUCTURE_MANAGE'),
  },
  {
    id: 'calendar', group: 'calendar', title: 'Find the school calendar', optional: true, manual: true,
    summary: 'Where school events and deadlines are kept.',
    why: 'Once the year is running, the calendar is the quickest way to see what is coming up across the school.',
    how: [
      'Open Calendar from the Academics menu.',
      'Look at the events for the current session and switch campus with the selector at the top if you have more than one.',
      'Use the view controls to move between month and list views.',
    ],
    path: '/calendar', after: ['session'],
    rule: all('CALENDAR_VIEW', 'CALENDAR_CREATE'),
  },
  {
    id: 'timetable', group: 'teaching', title: 'Build a timetable', optional: true, manual: true,
    summary: 'Weekly lessons for each class section.',
    why: 'Teachers and students see their week here. A timetable only becomes visible to them once you publish it.',
    how: [
      'Open Timetables from the Academics menu.',
      'Click New timetable and choose the session and term.',
      'Open the new timetable, add lessons for each section, then publish the version when it looks right.',
    ],
    tip: 'Lessons are edited in a draft. Publishing freezes that version; later changes go into a new draft.',
    path: '/academics/timetables', target: 'New timetable', after: ['terms', 'sections', 'subjects'],
    rule: all('TIMETABLE_CREATE', 'TIMETABLE_UPDATE', 'TIMETABLE_PUBLISH'),
  },
  {
    id: 'attendance', group: 'teaching', title: 'Mark attendance', optional: true, manual: true,
    summary: 'The daily register for a class section.',
    why: 'Attendance is the record parents ask about, and it feeds the reports you generate later.',
    how: [
      'Open Attendance from the Teaching menu.',
      'Choose the class section and the date, then mark anyone who is absent or late.',
      'Click Save register. Use Mark everyone present first if the whole class was in.',
    ],
    path: '/attendance', target: 'Save register', after: ['sections', 'students'],
    rule: all('ATTENDANCE_VIEW', 'ATTENDANCE_MARK'),
  },
  {
    id: 'reportCards', group: 'teaching', title: 'Find report cards', optional: true, manual: true,
    summary: 'Generate and download a term report for a student.',
    why: 'This is where grades become a report parents can read, so it is worth knowing before results are due.',
    how: [
      'Open Report cards from the Teaching menu.',
      'Choose a student and a term, then click Generate class results if needed.',
      'Download the PDF or print the report from the student card.',
    ],
    path: '/report-cards', target: 'Generate class results', after: ['grades', 'assessments', 'students'],
    rule: all('RESULT_VIEW', 'RESULT_GENERATE'),
  },
  {
    id: 'news', group: 'communication', title: 'Post school news', optional: true, manual: true,
    summary: 'The news parents and staff see in the mobile app.',
    why: 'One post reaches the whole school, so it is the fastest way to tell everyone about an event or a change.',
    how: [
      'Open News from the Communication menu.',
      'Click New post, write the message and choose who should see it.',
      'Save it as a draft first if you want to check it, then publish when ready.',
    ],
    path: '/communication/news', target: 'New post',
    rule: all('ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_CREATE'),
  },
]

export const STEP_BY_ID = Object.fromEntries(STEPS.map((s) => [s.id, s])) as Record<StepId, GuideStep>

/** What the school's data says about each step. `undefined` means not known (not loaded, or the person may not look). */
export type Signals = Partial<Record<StepId, boolean>>
export type Notes = Partial<Record<StepId, string>>

export type StepState = 'done' | 'todo' | 'skipped' | 'unavailable'

export interface GuideItem {
  step: GuideStep
  state: StepState
  /** done because the data shows it, not because someone marked it */
  auto: boolean
  /** earlier steps that are still open, so a failure here is likely down to them */
  waitingFor: GuideStep[]
  note?: string
}

export interface GuideProgress {
  items: GuideItem[]
  current: GuideItem | null
  done: number
  total: number
  percent: number
  complete: boolean
  /** has enough setup steps to be worth guiding; narrow users (a teacher, a bursar) never see the guide */
  eligible: boolean
}

/** A person needs at least this many setup steps they are allowed to do before the guide is shown. */
export const MIN_STEPS_TO_GUIDE = 3

export const availableSteps = (allows: (r: Rule) => boolean) => STEPS.filter((s) => allows(s.rule))
export const isEligible = (allows: (r: Rule) => boolean) => availableSteps(allows).filter((s) => !s.optional).length >= MIN_STEPS_TO_GUIDE

export function evaluate(input: { allows: (r: Rule) => boolean; signals: Signals; notes?: Notes; manualDone: readonly string[]; skipped: readonly string[] }): GuideProgress {
  const { allows, signals, notes = {}, manualDone, skipped } = input
  const doneNow = (s: GuideStep) => signals[s.id] === true || manualDone.includes(s.id)
  const items: GuideItem[] = STEPS.map((step) => {
    const available = allows(step.rule)
    const done = doneNow(step)
    const state: StepState = !available ? 'unavailable' : done ? 'done' : skipped.includes(step.id) ? 'skipped' : 'todo'
    const waitingFor = state === 'todo' ? (step.after ?? []).map((id) => STEP_BY_ID[id]).filter((p) => allows(p.rule) && !doneNow(p)) : []
    return { step, state, auto: signals[step.id] === true, waitingFor, note: state === 'todo' ? notes[step.id] : undefined }
  })
  const counted = items.filter((i) => i.state === 'done' || (i.state === 'todo' && !i.step.optional))
  const done = counted.filter((i) => i.state === 'done').length
  const total = counted.length
  const current = items.find((i) => i.state === 'todo' && !i.step.optional) ?? items.find((i) => i.state === 'todo') ?? null
  return {
    items, current, done, total,
    percent: total === 0 ? 0 : Math.round((done / total) * 100),
    complete: !items.some((i) => i.state === 'todo' && !i.step.optional),
    eligible: isEligible(allows),
  }
}

/** The first open step after `id` in the guide's order, or null. Optional steps come last if nothing required is open. */
export function nextOpen(items: GuideItem[], id: StepId): GuideItem | null {
  const at = items.findIndex((i) => i.step.id === id)
  const later = items.slice(at + 1).filter((i) => i.state === 'todo')
  const earlier = items.slice(0, Math.max(at, 0)).filter((i) => i.state === 'todo')
  const pool = [...later, ...earlier]
  return pool.find((i) => !i.step.optional) ?? pool[0] ?? null
}

// ---- turning list data into signals (kept here so it can be tested) ----

export const anyRows = (rows?: readonly unknown[] | null): boolean | undefined => (rows ? rows.length > 0 : undefined)

export interface SessionLike { id?: string; isCurrent?: boolean; isArchived?: boolean }
/** The session the guide looks at for terms: the current one, else the first that is not archived. */
export function pickSession<T extends SessionLike>(sessions?: readonly T[] | null): T | undefined {
  if (!sessions) return undefined
  return sessions.find((s) => s.isCurrent) ?? sessions.find((s) => !s.isArchived) ?? sessions[0]
}
export const sessionNote = (sessions?: readonly SessionLike[] | null) =>
  sessions && sessions.length > 0 && !sessions.some((s) => s.isCurrent) ? 'A session exists but none is marked current yet. Open the ⋯ menu beside it and choose Make current.' : undefined

export interface RoleLike { systemRole?: boolean; permissionCodes?: readonly string[]; name?: string }
/** A role the school made itself and gave at least one permission. */
export const roleReady = (roles?: readonly RoleLike[] | null): boolean | undefined => (roles ? roles.some((r) => !r.systemRole && (r.permissionCodes?.length ?? 0) > 0) : undefined)
export const roleNote = (roles?: readonly RoleLike[] | null) =>
  roles && roles.some((r) => !r.systemRole) && !roleReady(roles) ? 'You have a role but it has no permissions yet. Open it from the list and tick what it should allow.' : undefined

export interface StaffLike { id?: string; email?: string; active?: boolean; roles?: readonly string[] }
export interface Me { id?: string; email?: string }
export const otherStaff = (staff: readonly StaffLike[], me: Me) =>
  staff.filter((s) => s.active !== false && s.id !== me.id && (s.email ?? '').toLowerCase() !== (me.email ?? '').toLowerCase())
export const staffAdded = (staff: readonly StaffLike[] | null | undefined, me: Me): boolean | undefined => (staff ? otherStaff(staff, me).length > 0 : undefined)
export const roleAssigned = (staff: readonly StaffLike[] | null | undefined, me: Me): boolean | undefined => (staff ? otherStaff(staff, me).some((s) => (s.roles?.length ?? 0) > 0) : undefined)
export const staffNote = (staff: readonly StaffLike[] | null | undefined, me: Me) =>
  staff && otherStaff(staff, me).length > 0 && !roleAssigned(staff, me) ? 'Someone has been added but has no role yet.' : undefined

/** Steps for a step list the page shows: "Step 3 of 11" counts only what this person can do. */
export function position(items: GuideItem[], id: StepId): { n: number; of: number } {
  const mine = items.filter((i) => i.state !== 'unavailable' && !(i.step.optional && i.state !== 'done' && i.step.id !== id))
  return { n: Math.max(1, mine.findIndex((i) => i.step.id === id) + 1), of: mine.length }
}

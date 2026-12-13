import { Page } from 'playwright-core';
import {
  chooseCombobox,
  clickButton,
  clickLink,
  clickTab,
  markAttendanceSample,
  openFirstRow,
  openFirstRowMenu,
  openRow,
  openRowMenu,
} from './actions';

export interface Scenario {
  id: string;
  module: 'a' | 'b' | 'c' | 'd' | 'general';
  file: string;
  route: string;
  title: string;
  alt: string;
  caption: string;
  ready?: string;
  parent?: boolean;
  workflow?: boolean;
  /** The demo tenant has no suitable state; keep the docs slot pending. */
  pending?: boolean;
  prepare?: (page: Page) => Promise<void>;
  /** Capture full page (default true). */
  fullPage?: boolean;
}

const tab = (page: Page, label: string) => clickTab(page, label);

export const SCENARIOS: Scenario[] = [
  {
    id: 'dashboard-admin',
    module: 'a',
    file: 'dashboard-admin.png',
    route: '/',
    title: 'Dashboard — school owner',
    alt: 'School OS dashboard for the Greenfield Academy school owner showing headline counts, Where to next and Your access here',
    caption: 'Greenfield Academy dashboard for the school owner, with the headline counts, Where to next and Your access here sections.',
    ready: 'Where to next',
  },
  {
    id: 'students-list',
    module: 'a',
    file: 'students-list.png',
    route: '/students',
    title: 'Students list',
    alt: 'Students page showing the search, filters and enrolled student rows in Greenfield Academy',
    caption: 'Students list in Greenfield Academy with the search, filters and enrolled student rows.',
    ready: 'Students',
  },
  {
    id: 'parents-list',
    module: 'a',
    file: 'parents-list.png',
    route: '/parents',
    title: 'Parents and guardians list',
    alt: 'Parents and guardians page showing linked children and the row action menu',
    caption: 'Parents and guardians list with linked students and the row action menu open.',
    ready: 'Parents',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'dashboard-parent',
    module: 'a',
    file: 'dashboard-parent.png',
    route: '/',
    title: 'Dashboard — parent',
    alt: 'Parent portal dashboard showing the calendar banner, family snapshot, performance summary and linked child cards',
    caption: 'Parent portal dashboard showing the calendar banner, family snapshot, performance summary and enriched child cards.',
    ready: 'Where to next',
    parent: true,
  },
  {
    id: 'children-list',
    module: 'a',
    file: 'children-list.png',
    route: '/children',
    title: 'My children',
    alt: 'My children page for a guardian with linked students and their class, teacher, attendance and fee summaries',
    caption: 'My children for a guardian with two linked students and their class, attendance and fee summaries.',
    ready: 'My children',
    parent: true,
  },
  {
    id: 'child-schedule',
    module: 'a',
    file: 'child-schedule.png',
    route: '/child-schedule',
    title: 'Child schedule',
    alt: 'Child schedule page with the current session and active term prefilled for one linked child',
    caption: 'Child schedule with the current session and active term prefilled for one linked child.',
    ready: 'Child schedule',
    parent: true,
  },
  {
    id: 'staff-list',
    module: 'a',
    file: 'staff-list.png',
    route: '/staff',
    title: 'Staff list',
    alt: 'Staff page showing role badges and the Assign a role row action',
    caption: 'Staff list showing role badges and the row action menu.',
    ready: 'Staff',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'sessions-terms',
    module: 'a',
    file: 'sessions-terms.png',
    route: '/academics/sessions',
    title: 'Sessions and terms',
    alt: 'Sessions and terms page with the current session expanded and the Make current row action',
    caption: 'Sessions and terms with the current session, one active term and the row action menu.',
    ready: 'Sessions',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'classes-list',
    module: 'a',
    file: 'classes-list.png',
    route: '/academics/classes',
    title: 'Classes list',
    alt: 'Classes page showing the class list with levels',
    caption: 'Classes list with levels in Greenfield Academy.',
    ready: 'Classes',
  },
  {
    id: 'classes-sections',
    module: 'a',
    file: 'classes-sections.png',
    route: '/academics/classes',
    title: 'Class sections',
    alt: 'Sections tab for one class showing capacity and class teacher',
    caption: 'Sections tab for one class, showing capacity and class teacher.',
    ready: 'Classes',
    prepare: async (page) => { await tab(page, 'Sections'); await openFirstRowMenu(page); },
  },
  {
    id: 'subjects-list',
    module: 'a',
    file: 'subjects-list.png',
    route: '/academics/subjects',
    title: 'Subjects list',
    alt: 'Subjects page showing short codes and the edit action',
    caption: 'Subjects list with short codes and the row action menu open.',
    ready: 'Subjects',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'timetables-published',
    module: 'b',
    file: 'timetables-published.png',
    route: '/academics/timetables',
    title: 'Published timetable',
    alt: 'Published timetable detail showing the weekly grid with subject, teacher and room',
    caption: 'Published timetable detail showing the weekly grid, version history and published/draft states.',
    ready: 'Timetables',
    prepare: async (page) => { await clickLink(page, 'Automated Test Timetable'); },
  },
  {
    id: 'assessments-detail',
    module: 'b',
    file: 'assessments-detail.png',
    route: '/academics/assessments',
    title: 'Assessment detail',
    alt: 'Published assessment detail showing sessions, candidates and invigilators',
    caption: 'Published assessment detail with its session, candidate count, invigilator and version history.',
    ready: 'Assessments',
    prepare: async (page) => { await clickLink(page, 'Automated Midterm Exam 6358'); },
  },
  {
    id: 'calendar-events',
    module: 'b',
    file: 'calendar-events.png',
    route: '/calendar',
    title: 'Calendar events',
    alt: 'Calendar showing school events across the selected month range',
    caption: 'Calendar showing school events in the current calendar view.',
    ready: 'Calendar',
  },
  {
    id: 'my-schedule',
    module: 'b',
    file: 'my-schedule.png',
    route: '/my-schedule',
    title: 'My schedule',
    alt: 'My schedule with the My timetable tab selected and the tab bar visible',
    caption: 'My schedule with one published lesson and the My timetable, My assessments and Invigilation tabs visible.',
    ready: 'My schedule',
  },
  {
    id: 'attendance-mark',
    module: 'b',
    file: 'attendance-mark.png',
    route: '/attendance',
    title: 'Attendance mark register',
    alt: 'Attendance mark register showing Present, Absent, Late and Excused statuses with a Save action',
    caption: 'Attendance mark register for a real class section with mixed statuses and the Save register action.',
    ready: 'Attendance',
    prepare: async (page) => {
      await tab(page, 'Mark register');
      await chooseCombobox(page, 'Choose a section', 'JSS 1', 'JSS 1A');
      await markAttendanceSample(page);
    },
  },
  {
    id: 'grading-setup',
    module: 'b',
    file: 'grading-setup.png',
    route: '/grading',
    title: 'Assessment setup',
    alt: 'Scores and grading setup showing assessment component weights totalling 100 percent and the lock control',
    caption: 'Assessment setup with component weights totalling 100% and the class lock control.',
    ready: 'Scores',
    prepare: async (page) => { await tab(page, 'Assessment setup'); },
  },
  {
    id: 'report-cards',
    module: 'b',
    file: 'report-cards.png',
    route: '/report-cards',
    title: 'Report cards',
    alt: 'Report cards page showing generated results and available report actions',
    caption: 'Report cards page showing generated student results and available actions.',
    ready: 'Report cards',
  },
  {
    id: 'finance-overview',
    module: 'c',
    file: 'finance-overview.png',
    route: '/finance/fees',
    title: 'Finance navigation',
    alt: 'Finance workspace showing the shared header and the Fees, Bills, Payments and Financial reports navigation entries',
    caption: 'Finance workspace with the shared header and the four finance screens visible in the sidebar.',
    ready: 'Fees',
  },
  {
    id: 'finance-fees',
    module: 'c',
    file: 'finance-fees.png',
    route: '/finance/fees',
    title: 'Fees catalogue',
    alt: 'Fees catalogue showing compulsory and optional fees for the current session',
    caption: 'Fees catalogue showing six active fee charges for demo class sections.',
    ready: 'Fees',
  },
  {
    id: 'finance-bills',
    module: 'c',
    file: 'finance-bills.png',
    route: '/finance/bills',
    title: 'Bills',
    alt: 'Bills page showing session and class filters, a selected student, bill totals and unpaid fee lines',
    caption: 'Bills for a selected student with session/class filters, totals and fee lines.',
    ready: 'Bills',
    prepare: async (page) => {
      await chooseCombobox(page, 'Search by name or number…', 'Tobi', 'Tobi Nwosu');
    },
  },
  {
    id: 'finance-payments',
    module: 'c',
    file: 'finance-payments.png',
    route: '/finance/payments',
    title: 'Payments',
    alt: 'Payments list showing status filters, sorting and the payment row action menu',
    caption: 'Payments list with filters, sorting and row actions for receipts and review.',
    ready: 'Payments',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'finance-reports',
    module: 'c',
    file: 'finance-reports.png',
    route: '/finance/reports',
    title: 'Financial reports',
    alt: 'Financial reports summary cards and one breakdown table',
    caption: 'Financial reports summary cards for the demo branch, covering all time.',
    ready: 'Financial reports',
  },
  {
    id: 'communication-navigation',
    module: 'c',
    file: 'communication-navigation.png',
    route: '/communication/news',
    title: 'Communication navigation',
    alt: 'Application sidebar with the Communication group expanded showing News, Announcements, Messages, Forms and Notifications',
    caption: 'Communication navigation with all five entries visible together.',
    ready: 'News',
  },
  {
    id: 'news-list',
    module: 'c',
    file: 'news-list.png',
    route: '/communication/news',
    title: 'News list',
    alt: 'News list showing school posts and their publication statuses',
    caption: 'News list showing school posts and their publication statuses.',
    ready: 'News',
  },
  {
    id: 'announcements-compose',
    module: 'c',
    file: 'announcements-compose.png',
    route: '/communication/broadcasts',
    title: 'Announcement composer',
    alt: 'Announcement composer showing the audience selector and channel choices',
    caption: 'Announcement composer with audience and channel choices.',
    ready: 'Announcements',
    prepare: async (page) => { await clickButton(page, ['New announcement', 'Compose', 'Create announcement']); },
  },
  {
    id: 'messages-thread',
    module: 'c',
    file: 'messages-thread.png',
    route: '/communication/messages',
    title: 'Messages list',
    alt: 'Internal messages list showing three real messages with recipients and timestamps',
    caption: 'Internal messages list showing three messages with recipients and timestamps.',
    ready: 'Messages',
  },
  {
    id: 'forms-builder',
    module: 'c',
    file: 'forms-builder.png',
    route: '/forms',
    title: 'Form detail and preview',
    alt: 'Archived form detail showing its fields and live preview',
    caption: 'Archived form detail with its fields and live preview.',
    ready: 'Forms',
    prepare: async (page) => { await openFirstRow(page); },
  },
  {
    id: 'notifications-list',
    module: 'c',
    file: 'notifications-list.png',
    route: '/notifications',
    title: 'Notifications',
    alt: 'Notifications page showing school alerts and their read states',
    caption: 'Notifications list showing school alerts and their read states.',
    ready: 'Notifications',
  },
  {
    id: 'library-books',
    module: 'd',
    file: 'library-books.png',
    route: '/library',
    title: 'Library books',
    alt: 'Library Books tab showing one available title and the Books, Loans and Report tabs',
    caption: 'Library Books tab with one available title and the Books, Loans and Report tabs.',
    ready: 'Library',
  },
  {
    id: 'reports-list',
    module: 'd',
    file: 'reports-list.png',
    route: '/reports',
    title: 'Reports',
    alt: 'Reports list showing one ready report job and the row action menu',
    caption: 'Reports list with one ready job and the row action menu.',
    ready: 'Reports',
    prepare: async (page) => { await openFirstRowMenu(page); },
  },
  {
    id: 'audit-detail',
    module: 'd',
    file: 'audit-detail.png',
    route: '/audit',
    title: 'Audit history',
    alt: 'Audit history with filters applied and the change detail dialog',
    caption: 'Audit history with its filters and the formatted change detail dialog.',
    ready: 'Audit',
    prepare: async (page) => { await openFirstRow(page); },
  },
  {
    id: 'access-user-detail',
    module: 'd',
    file: 'access-user-detail.png',
    route: '/admin/users',
    title: 'User detail',
    alt: 'User detail showing a teacher role assignment scoped to one branch',
    caption: 'User detail showing a teacher role assignment scoped to Main Campus.',
    ready: 'Users',
    prepare: async (page) => { await openFirstRow(page); },
  },
  {
    id: 'settings-organization',
    module: 'd',
    file: 'settings-organization.png',
    route: '/admin/organization',
    title: 'Organization settings',
    alt: 'Organization settings showing the six tab labels and School details form',
    caption: 'Organization settings with the six tabs and the School details form.',
    ready: 'Organization',
  },
  {
    id: 'settings-danger-zone',
    module: 'd',
    file: 'settings-danger-zone.png',
    route: '/admin/organization',
    title: 'Organization danger zone',
    alt: 'Organization settings Danger zone tab in the school owner context',
    caption: 'Danger zone tab in the school owner context.',
    ready: 'Organization',
    prepare: async (page) => { await tab(page, 'Danger zone'); },
  },
  {
    id: 'settings-payment-settings',
    module: 'd',
    file: 'settings-payment-settings.png',
    route: '/admin/payment-settings',
    title: 'Payment settings',
    alt: 'Payment settings page showing manual bank transfer details, Paystack provider fields and base currency',
    caption: 'Payment settings with manual bank transfer details, online provider configuration and the school base currency.',
    ready: 'Payment settings',
  },
  {
    id: 'settings-custom-fields',
    module: 'd',
    file: 'settings-custom-fields.png',
    route: '/admin/custom-fields',
    title: 'Custom fields',
    alt: 'Custom fields manager for Students with the Additional information live preview',
    caption: 'Custom fields for Students with two fields and the live preview.',
    ready: 'Custom fields',
    prepare: async (page) => { await tab(page, 'Students'); },
  },
  {
    id: 'files-list',
    module: 'd',
    file: 'files-list.png',
    route: '/files',
    title: 'Files',
    alt: 'Files page showing storage usage and uploaded school files',
    caption: 'Files page showing storage usage and uploaded school files.',
    ready: 'Files',
  },
  {
    id: 'legal-agreements',
    module: 'd',
    file: 'legal-agreements.png',
    route: '/legal',
    title: 'Legal agreements',
    alt: 'Legal agreements page showing agreement statuses',
    caption: 'Legal agreements page showing the statuses of school legal documents.',
    ready: 'Legal',
  },
  {
    id: 'support-list',
    module: 'd',
    file: 'support-list.png',
    route: '/support',
    title: 'Support',
    alt: 'Support tickets page showing ticket statuses and filters',
    caption: 'Support tickets page showing ticket statuses and available filters.',
    ready: 'Support',
  },
  {
    id: 'organization-overview',
    module: 'a',
    file: 'organization-overview.png',
    route: '/organization-overview',
    title: 'Organization overview',
    alt: 'Organization overview showing school-wide counts, alerts, campus distribution and recent terms',
    caption: 'Organization overview with whole-school counts, needs attention, campus distribution and quick actions.',
    ready: 'Organization overview',
  },
  {
    id: 'gate-dashboard',
    module: 'a',
    file: 'gate-dashboard.png',
    route: '/gate',
    title: 'Gate & student safety',
    alt: 'Gate and student safety dashboard showing on-campus stats and recent gate activity',
    caption: 'Gate & student safety dashboard showing campus presence, recent activity and gate controls.',
    ready: 'Gate & student safety',
  },
  {
    id: 'child-safety',
    module: 'a',
    file: 'child-safety.png',
    route: '/child-safety',
    title: 'Child safety & pickup',
    alt: 'Child safety and pickup page showing a linked child presence, authorizations and movement timeline',
    caption: 'Child safety & pickup page showing a linked child’s presence, pickup authorizations and movement timeline.',
    ready: 'Child safety & pickup',
    parent: true,
  },
  {
    id: 'report-card-designer',
    module: 'b',
    file: 'report-card-designer.png',
    route: '/report-card-designer',
    title: 'Report card designer',
    alt: 'Report card designer showing template gallery and design controls',
    caption: 'Report card designer with template gallery and design controls for report card layouts.',
    ready: 'Report card designer',
  },
  {
    id: 'assignments-list',
    module: 'b',
    file: 'assignments-list.png',
    route: '/assignments',
    title: 'Assignments',
    alt: 'Assignments page showing assignment statuses, audience and submission counts',
    caption: 'Assignments list showing assignment status, type, audience and submission progress.',
    ready: 'Assignments',
  },
  {
    id: 'student-id-card-tools',
    module: 'a',
    file: 'student-id-card-tools.png',
    route: '/students',
    title: 'Student ID card tools',
    alt: 'Student detail profile showing student photo and ID card management tools',
    caption: 'Student detail profile with photo and ID card management tools.',
    ready: 'Students',
    prepare: async (page) => { await openFirstRow(page); await clickTab(page, 'Profile'); },
  },
  {
    id: 'student-id-card-settings',
    module: 'd',
    file: 'student-id-card-settings.png',
    route: '/admin/organization',
    title: 'Student ID card settings',
    alt: 'Organization settings Names and documents tab showing student ID card design and report card signatory controls',
    caption: 'Organization Names & documents settings showing student ID card design and report-card signatory controls.',
    ready: 'Organization',
    prepare: async (page) => { await clickTab(page, 'Names & documents'); },
    fullPage: false,
  },
  {
    id: 'subscription-plan',
    module: 'd',
    file: 'subscription-plan.png',
    route: '/subscription',
    title: 'Subscription & limits',
    alt: 'Subscription and limits page showing the current plan, resource usage and payment history',
    caption: 'Subscription & limits showing the current plan, resource usage and payment history.',
    ready: 'Subscription',
  },
  {
    id: 'recruitment-vacancies',
    module: 'd',
    file: 'recruitment-vacancies.png',
    route: '/careers/recruitment/vacancies',
    title: 'Recruitment vacancies',
    alt: 'Recruitment vacancies page showing job openings and actions',
    caption: 'Recruitment vacancies list with controls to manage job openings.',
    ready: 'Vacancies',
  },
  {
    id: 'recruitment-applications',
    module: 'd',
    file: 'recruitment-applications.png',
    route: '/careers/recruitment/applications',
    title: 'Recruitment applications',
    alt: 'Recruitment applications page showing candidate applications',
    caption: 'Recruitment applications review screen.',
    ready: 'Applications',
  },
  {
    id: 'recruitment-interviews',
    module: 'd',
    file: 'recruitment-interviews.png',
    route: '/careers/recruitment/interviews',
    title: 'Recruitment interviews',
    alt: 'Recruitment interviews page showing scheduled interviews',
    caption: 'Recruitment interviews view for scheduling and tracking.',
    ready: 'Interviews',
  },
  {
    id: 'recruitment-evaluation-templates',
    module: 'd',
    file: 'recruitment-evaluation-templates.png',
    route: '/careers/recruitment/evaluation-templates',
    title: 'Recruitment evaluation templates',
    alt: 'Recruitment evaluation templates page',
    caption: 'Evaluation templates used for interview scoring.',
    ready: 'Evaluation templates',
  },
  {
    id: 'recruitment-onboarding',
    module: 'd',
    file: 'recruitment-onboarding.png',
    route: '/careers/recruitment/onboarding',
    title: 'Recruitment onboarding',
    alt: 'Recruitment onboarding page showing onboarding handoffs',
    caption: 'Recruitment onboarding tracking for accepted offers.',
    ready: 'Onboarding',
  },
  {
    id: 'recruitment-onboarding-templates',
    module: 'd',
    file: 'recruitment-onboarding-templates.png',
    route: '/careers/recruitment/onboarding-templates',
    title: 'Recruitment onboarding templates',
    alt: 'Recruitment onboarding templates page',
    caption: 'Onboarding templates and versions.',
    ready: 'Onboarding templates',
  },
];

export const CAPTURE_SCENARIOS = SCENARIOS.filter((s) => !s.pending);

export const SCENARIO_BY_ID = new Map(SCENARIOS.map((s) => [s.id, s]));

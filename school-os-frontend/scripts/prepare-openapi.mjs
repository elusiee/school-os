// Derives openapi/derived.json from openapi/openapi.yaml (the source of truth, never edited).
// The only changes: strip the "/{schoolSlug}/api/v1" prefix and the schoolSlug path parameter,
// because the API client injects the tenant into the base URL once, for every request.
import { readFileSync, writeFileSync } from 'node:fs'
import { parse } from 'yaml'

const spec = parse(readFileSync('openapi/openapi.yaml', 'utf8'))
const PREFIX = '/{schoolSlug}/api/v1'
const paths = {}
let count = 0
for (const [path, item] of Object.entries(spec.paths)) {
  // Platform-admin endpoints live under /admin/api/v1, not under a school. They get their own client later.
  if (/^(\/\{schoolSlug\})?\/api\/v1\/admin(\/|$)/.test(path)) continue
  const next = path.startsWith(PREFIX) ? path.slice(PREFIX.length) : path.startsWith('/api/v1/') ? path.slice('/api/v1'.length) : path
  const copy = structuredClone(item)
  for (const [method, op] of Object.entries(copy)) {
    if (!op || typeof op !== 'object' || !op.operationId) continue
    count++
    if (Array.isArray(op.parameters)) {
      op.parameters = op.parameters.filter((p) => !(p.in === 'path' && p.name === 'schoolSlug'))
    }
  }
  paths[next] = copy
}
spec.paths = paths

// Contract changes the backend has agreed but openapi.yaml does not contain yet.
// They are applied to the DERIVED copy only, and each one switches itself off once the real
// contract already has the change, so a fresh export from the backend simply replaces them.
const ref = (name) => ({ $ref: `#/components/schemas/${name}` })
/** Point every successful response of an operation at a different schema. */
const retype = (op, schema) => {
  for (const [code, res] of Object.entries(op?.responses ?? {})) {
    if (!code.startsWith('2') || !res.content) continue
    for (const media of Object.values(res.content)) media.schema = schema
  }
}
const op = (paths, path, method) => paths[path]?.[method]
const arrayOf = (schema) => ({ type: 'array', items: schema })

const PENDING = [
  {
    name: 'ReportCardResponse carries term, classSection, academicSession and classTeacherName',
    apply(schemas) {
      const rc = schemas.ReportCardResponse
      if (!rc || rc.properties.classTeacherName) return false
      for (const k of ['termId', 'classSectionId', 'academicYearId']) delete rc.properties[k]
      Object.assign(rc.properties, { term: ref('Term'), classSection: ref('ClassSection'), academicSession: ref('AcademicSession'), classTeacherName: { type: 'string' } })
      return true
    },
  },
  {
    name: 'StudentCreateRequest.admissionNumber is optional (the backend generates it when automatic numbering is on)',
    apply(schemas) {
      const req = schemas.StudentCreateRequest
      if (!req?.required?.includes('admissionNumber')) return false
      req.required = req.required.filter((r) => r !== 'admissionNumber')
      return true
    },
  },
  {
    name: 'ClassSectionResponse (class, session and teacher names) for the three section operations',
    apply(schemas, paths) {
      if (schemas.ClassSectionResponse) return false
      schemas.ClassSectionResponse = { type: 'object', properties: {
        id: { type: 'string', format: 'uuid' }, name: { type: 'string' }, capacity: { type: 'integer', format: 'int32' }, isActive: { type: 'boolean' },
        classId: { type: 'string', format: 'uuid' }, className: { type: 'string' },
        academicSessionId: { type: 'string', format: 'uuid' }, academicSessionName: { type: 'string' },
        classTeacherId: { type: 'string', format: 'uuid' }, classTeacherName: { type: 'string' } } }
      const one = ref('ClassSectionResponse')
      retype(op(paths, '/academics/class-sections', 'get'), arrayOf(one))
      retype(op(paths, '/academics/class-sections', 'post'), one)
      retype(op(paths, '/academics/class-sections/{sectionId}', 'patch'), one)
      return true
    },
  },
  {
    name: 'UserRoleAssignmentResponse (limits with readable names) for the three role assignment operations',
    apply(schemas, paths) {
      if (schemas.UserRoleAssignmentResponse) return false
      schemas.AssignmentResource = { type: 'object', properties: {
        id: { type: 'string', format: 'uuid' }, resourceType: { type: 'string', enum: ['CLASS_SECTION', 'CLASS', 'SUBJECT', 'STUDENT', 'RESULT', 'ASSESSMENT_CONFIG'] },
        resourceId: { type: 'string', format: 'uuid' }, name: { type: 'string' } } }
      schemas.UserRoleAssignmentResponse = { type: 'object', properties: {
        id: { type: 'string', format: 'uuid' }, role: ref('RoleInfo'), scopeType: { type: 'string', enum: ['ORGANIZATION', 'BRANCH'] },
        branchId: { type: 'string', format: 'uuid' }, branchName: { type: 'string' }, resources: arrayOf(ref('AssignmentResource')), createdAt: { type: 'string', format: 'date-time' } } }
      const one = ref('UserRoleAssignmentResponse')
      retype(op(paths, '/users/{userId}/roles', 'get'), arrayOf(one))
      retype(op(paths, '/users/{userId}/roles/effective', 'get'), arrayOf(one))
      retype(op(paths, '/users/{userId}/roles', 'post'), one)
      return true
    },
  },
  {
    name: 'GET /parents/{parentId}/students (children linked to a parent)',
    apply(schemas, paths) {
      if (paths['/parents/{parentId}/students']?.get) return false
      const item = (paths['/parents/{parentId}/students'] ??= {})
      schemas.LinkedChildResponse = { type: 'object', properties: {
        studentProfileId: { type: 'string', format: 'uuid' }, firstName: { type: 'string' }, lastName: { type: 'string' }, admissionNumber: { type: 'string' },
        branchId: { type: 'string', format: 'uuid' }, branchName: { type: 'string' }, classSectionName: { type: 'string' }, relationship: { type: 'string' }, isPrimaryContact: { type: 'boolean' } } }
      const parentId = { name: 'parentId', in: 'path', required: true, schema: { type: 'string', format: 'uuid' } }
      item.get = { tags: ['parent-lifecycle-controller'], operationId: 'listLinkedChildren', parameters: [parentId],
        responses: { 200: { description: 'OK', content: { '*/*': { schema: arrayOf(ref('LinkedChildResponse')) } } } } }
      return true
    },
  },
  {
    name: 'ScopeInfo.resources (the classes, subjects or students an assignment is limited to)',
    apply(schemas) {
      const scopeInfo = schemas.ScopeInfo
      if (!scopeInfo || scopeInfo.properties?.resources) return false
      schemas.ResourceInfo ??= { type: 'object', properties: {
        id: { type: 'string', format: 'uuid' },
        type: { type: 'string', enum: ['CLASS_SECTION', 'CLASS', 'SUBJECT', 'STUDENT', 'RESULT', 'ASSESSMENT_CONFIG'] },
        resourceId: { type: 'string', format: 'uuid' } } }
      scopeInfo.properties.resources = arrayOf(ref('ResourceInfo'))
      return true
    },
  },
  {
    name: 'GET /users/branch/parents accepts optional branchId',
    apply(schemas, paths) {
      const getOp = op(paths, '/users/branch/parents', 'get')
      if (!getOp) return false
      if (Array.isArray(getOp.parameters) && getOp.parameters.some(p => p.name === 'branchId')) return false
      getOp.parameters = getOp.parameters || []
      getOp.parameters.unshift({ name: 'branchId', in: 'query', required: false, schema: { type: 'string', format: 'uuid' } })
      return true
    },
  },
  {
    name: 'Excel score uploads are multipart/form-data (the export labels them application/json, but the controller takes @RequestParam MultipartFile)',
    apply(_schemas, paths) {
      let changed = false
      for (const [path, method] of [['/grading/scores/upload', 'post'], ['/grading/scores/subject/upload', 'post']]) {
        const body = op(paths, path, method)?.requestBody
        const json = body?.content?.['application/json']
        if (!json || body.content['multipart/form-data']) continue
        body.content = { 'multipart/form-data': json }
        changed = true
      }
      return changed
    },
  },
  {
    name: 'SubjectAssessmentsResponse.assessments items are { id, name, maxScore, weightPercentage, sequence } (springdoc merged them with the request-side Item)',
    apply(schemas) {
      const res = schemas.SubjectAssessmentsResponse
      // The backend now names this schema itself (AssessmentItemResponse), so there is nothing to correct.
      if (!res || schemas.AssessmentItemResponse || res.properties?.assessments?.items?.$ref === '#/components/schemas/SubjectAssessmentItem') return false
      schemas.SubjectAssessmentItem = {
        type: 'object',
        properties: { id: { type: 'string', format: 'uuid' }, name: { type: 'string' }, maxScore: { type: 'number' }, weightPercentage: { type: 'number' }, sequence: { type: 'integer', format: 'int32' } },
      }
      res.properties.assessments.items = { $ref: '#/components/schemas/SubjectAssessmentItem' }
      return true
    },
  },
  {
    name: 'AssessmentConfigResponse carries termName, subjectName, className, branchId, organizationId',
    apply(schemas) {
      const res = schemas.AssessmentConfigResponse
      if (!res || res.properties?.termName) return false
      Object.assign(res.properties, {
        termName: { type: 'string' }, subjectName: { type: 'string' }, className: { type: 'string' },
        branchId: { type: 'string', format: 'uuid' }, organizationId: { type: 'string', format: 'uuid' },
      })
      return true
    },
  },
  {
    name: 'Timetable, assessment, venue, personal and public scheduling endpoints',
    apply(schemas, paths) {
      // Already exported by a later backend build.
      if (paths['/timetables']?.get) return false

      const uuid = { type: 'string', format: 'uuid' }
      const str = { type: 'string' }
      const optStr = { type: 'string', nullable: true }
      const int = { type: 'integer', format: 'int32' }
      const date = { type: 'string', format: 'date' }
      const time = { type: 'string', format: 'time' }
      const dateTime = { type: 'string', format: 'date-time' }
      const bool = { type: 'boolean' }
      const list = (items) => ({ type: 'array', items })
      const object = (properties, required) => ({ type: 'object', properties, ...(required ? { required } : {}) })
      const ok = (schema) => ({ description: 'OK', content: { 'application/json': { schema } } })
      const created = (schema) => ({ description: 'Created', content: { 'application/json': { schema } } })
      const noContent = { description: 'No content' }
      const pathParam = (name) => ({ name, in: 'path', required: true, schema: uuid })
      const queryParam = (name, schema = uuid) => ({ name, in: 'query', required: false, schema })
      const jsonBody = (schema) => ({ required: true, content: { 'application/json': { schema } } })
      const paged = (method, path, operationId, tag, summary, options = {}) => {
        const item = (paths[path] ??= {})
        item[method] = {
          tags: [tag], operationId, summary,
          ...(options.parameters ? { parameters: options.parameters } : {}),
          ...(options.body ? { requestBody: jsonBody(options.body) } : {}),
          responses: options.responses ?? { 200: ok(options.response), ...(options.created ? { 201: created(options.response) } : {}) },
        }
      }

      // ---------- schemas ----------
      schemas.ClassSectionRefResponse = object({ id: uuid, name: str })
      schemas.ScheduleValidationResponse = object({
        valid: bool, errors: list(ref('ValidationIssueResponse')), warnings: list(ref('ValidationIssueResponse')), validatedAt: dateTime,
      }, ['valid'])
      schemas.ValidationIssueResponse = object({ code: str, message: str, field: optStr, entityId: uuid })

      schemas.TimetablePeriodResponse = object({
        id: uuid, name: str, sequence: int, startTime: time, endTime: time, isBreak: bool, isActive: bool,
      })
      schemas.TimetablePeriodRequest = object({
        name: str, sequence: int, startTime: time, endTime: time, isBreak: bool, isActive: bool,
      }, ['name', 'sequence', 'startTime', 'endTime'])
      schemas.VenueResponse = object({
        id: uuid, name: str, venueType: { type: 'string', enum: ['CLASSROOM', 'EXAMINATION_HALL', 'LABORATORY', 'OTHER'] },
        capacity: int, isExamVenue: bool, isActive: bool,
      })
      schemas.VenueRequest = object({
        name: str, venueType: { type: 'string', enum: ['CLASSROOM', 'EXAMINATION_HALL', 'LABORATORY', 'OTHER'] },
        capacity: int, isExamVenue: bool, isActive: bool,
      }, ['name', 'venueType'])
      schemas.TimetableEntryResponse = object({
        id: uuid, groupId: uuid, classSectionId: uuid, classSectionName: str,
        subjectId: uuid, subjectName: str, subjectCode: str, teacherId: uuid, teacherName: str,
        venueId: uuid, venueName: str, dayOfWeek: str,
        startPeriodId: uuid, startPeriodName: str, startPeriodSequence: int, startTime: time,
        endPeriodId: uuid, endPeriodName: str, endPeriodSequence: int, endTime: time,
      })
      schemas.TimetableEntryRequest = object({
        classSectionId: uuid, subjectId: uuid, teacherId: uuid, venueId: uuid,
        dayOfWeek: { type: 'string', enum: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] },
        startPeriodId: uuid, endPeriodId: uuid, groupId: uuid,
      }, ['classSectionId', 'subjectId', 'teacherId', 'dayOfWeek', 'startPeriodId', 'endPeriodId'])
      schemas.BulkTimetableEntriesRequest = object({ entries: list(ref('TimetableEntryRequest')) }, ['entries'])
      schemas.CreateTimetableRequest = object({ name: str, academicSessionId: uuid, termId: uuid }, ['name', 'academicSessionId', 'termId'])
      schemas.UpdateTimetableRequest = object({ name: str })
      schemas.TimetableSummaryResponse = object({
        id: uuid, name: str, organizationId: uuid, branchId: uuid,
        academicSessionId: uuid, academicSessionName: str, termId: uuid, termName: str,
        activeVersionId: uuid, draftVersionId: uuid, versionCount: int, createdAt: dateTime,
      })
      schemas.TimetableVersionResponse = object({
        id: uuid, versionNumber: int, status: { type: 'string', enum: ['DRAFT', 'VALIDATED', 'PUBLISHED', 'SUPERSEDED', 'ARCHIVED'] },
        periodSnapshot: list({ type: 'object', additionalProperties: true }),
        validatedAt: dateTime, publishedAt: dateTime, publishedBy: uuid, publishedByName: str,
        supersededAt: dateTime, createdAt: dateTime, entryCount: int,
      })
      schemas.TimetableVersionDetailResponse = object({
        version: ref('TimetableVersionResponse'), entries: list(ref('TimetableEntryResponse')),
      })
      schemas.TimetableDetailResponse = object({
        timetable: ref('TimetableSummaryResponse'), versions: list(ref('TimetableVersionResponse')),
      })

      schemas.AssessmentSummaryResponse = object({
        id: uuid, name: str, assessmentType: str, description: str, organizationId: uuid, branchId: uuid,
        academicSessionId: uuid, academicSessionName: str, termId: uuid, termName: str,
        startDate: date, endDate: date, isActive: bool,
        activeVersionId: uuid, draftVersionId: uuid, versionCount: int,
        classSections: list(ref('ClassSectionRefResponse')), createdAt: dateTime,
      })
      schemas.AssessmentVersionResponse = object({
        id: uuid, versionNumber: int, status: { type: 'string', enum: ['DRAFT', 'VALIDATED', 'PUBLISHED', 'SUPERSEDED', 'ARCHIVED'] },
        validatedAt: dateTime, publishedAt: dateTime, publishedBy: uuid, publishedByName: str,
        supersededAt: dateTime, createdAt: dateTime, sessionCount: int,
      })
      schemas.AssessmentSessionResponse = object({
        id: uuid, assessmentName: str, assessmentType: str,
        subjectId: uuid, subjectName: str, subjectCode: str,
        assessmentDate: date, startTime: time, endTime: time, durationMinutes: { type: 'integer', format: 'int64' },
        venueId: uuid, venueName: str, status: str, notes: str,
        classSections: list(ref('ClassSectionRefResponse')), candidateCount: { type: 'integer', format: 'int64' },
        invigilators: list(ref('AssessmentInvigilatorResponse')),
      })
      schemas.AssessmentSessionRequest = object({
        subjectId: uuid, assessmentDate: date, startTime: time, endTime: time,
        venueId: uuid, classSectionIds: list(uuid), notes: str,
      }, ['subjectId', 'assessmentDate', 'startTime', 'endTime'])
      schemas.BulkAssessmentSessionsRequest = object({ sessions: list(ref('AssessmentSessionRequest')) }, ['sessions'])
      schemas.AssessmentCandidateResponse = object({
        id: uuid, studentProfileId: uuid, admissionNumber: str, firstName: str, lastName: str, source: str, included: bool,
      })
      schemas.CandidateAllocationRequest = object({
        classSectionIds: list(uuid), addStudentProfileIds: list(uuid), excludeStudentProfileIds: list(uuid), recreateClassDerived: bool,
      })
      schemas.AssessmentInvigilatorResponse = object({ id: uuid, userId: uuid, name: str, role: str })
      schemas.AssessmentInvigilatorRequest = object({
        userId: uuid, role: { type: 'string', enum: ['CHIEF', 'INVIGILATOR', 'ASSISTANT'] },
      }, ['userId'])
      schemas.AssessmentChangeResponse = object({
        id: uuid, versionId: uuid, actorId: uuid, actorName: str, changeType: str, details: str, createdAt: dateTime,
      })
      schemas.CreateAssessmentRequest = object({
        name: str, assessmentType: { type: 'string', enum: ['QUIZ', 'CONTINUOUS_ASSESSMENT', 'TEST', 'MID_TERM_EXAMINATION', 'FINAL_EXAMINATION', 'OTHER'] },
        description: str, academicSessionId: uuid, termId: uuid, startDate: date, endDate: date, classSectionIds: list(uuid),
      }, ['name', 'assessmentType', 'academicSessionId', 'termId', 'startDate', 'endDate'])
      schemas.UpdateAssessmentRequest = object({
        name: str, assessmentType: { type: 'string', enum: ['QUIZ', 'CONTINUOUS_ASSESSMENT', 'TEST', 'MID_TERM_EXAMINATION', 'FINAL_EXAMINATION', 'OTHER'] },
        description: str, startDate: date, endDate: date, classSectionIds: list(uuid), isActive: bool,
      })
      schemas.AssessmentDetailResponse = object({
        assessment: ref('AssessmentSummaryResponse'), versions: list(ref('AssessmentVersionResponse')),
      })
      schemas.AssessmentVersionDetailResponse = object({
        version: ref('AssessmentVersionResponse'), sessions: list(ref('AssessmentSessionResponse')),
      })

      schemas.PublicSettingsResponse = object({
        branchId: uuid, publicTimetableEnabled: bool, publicShowTeacherNames: bool, publicShowRoomNames: bool,
        publicTimetableSearchEngineIndexing: bool, publicAssessmentsEnabled: bool,
        publicAssessmentsShowInvigilatorNames: bool, publicAssessmentsShowVenues: bool,
        publicAssessmentsSearchEngineIndexing: bool, updatedAt: dateTime,
      })
      schemas.UpdatePublicSettingsRequest = object({
        publicTimetableEnabled: bool, publicShowTeacherNames: bool, publicShowRoomNames: bool,
        publicTimetableSearchEngineIndexing: bool, publicAssessmentsEnabled: bool,
        publicAssessmentsShowInvigilatorNames: bool, publicAssessmentsShowVenues: bool,
        publicAssessmentsSearchEngineIndexing: bool,
      })
      schemas.PersonalTimetableResponse = object({
        timetableId: uuid, timetableName: str, classSectionId: uuid, classSectionName: str, termName: str,
        versionId: uuid, versionNumber: int, publishedAt: dateTime,
        periods: list({ type: 'object', additionalProperties: true }), entries: list(ref('TimetableEntryResponse')),
      })
      schemas.StudentAssessmentScheduleResponse = object({
        studentProfileId: uuid, studentName: str, sessions: list(ref('AssessmentSessionResponse')),
      })
      schemas.PublicTimetablePeriod = object({
        name: str, sequence: int, startTime: time, endTime: time, isBreak: bool,
      })
      schemas.PublicTimetableEntry = object({
        classSectionName: str, subjectName: str, subjectCode: str, teacherName: str, venueName: str,
        dayOfWeek: str, periodName: str, startTime: time, endTime: time,
      })
      schemas.PublicTimetableResponse = object({
        schoolName: str, branchName: str, academicSessionName: str, termName: str, generatedAt: dateTime,
        searchEngineIndexing: bool, periods: list(ref('PublicTimetablePeriod')), entries: list(ref('PublicTimetableEntry')),
      })
      schemas.PublicAssessmentSession = object({
        subjectName: str, subjectCode: str, date: date, startTime: time, endTime: time, venueName: str,
        invigilatorNames: list(str), classSectionNames: list(str),
      })
      schemas.PublicAssessmentEvent = object({
        name: str, assessmentType: str, startDate: date, endDate: date, sessions: list(ref('PublicAssessmentSession')),
      })
      schemas.PublicAssessmentResponse = object({
        schoolName: str, branchName: str, academicSessionName: str, termName: str, generatedAt: dateTime,
        searchEngineIndexing: bool, assessments: list(ref('PublicAssessmentEvent')),
      })

      // ---------- regular timetable ----------
      const TT = 'timetable-controller'
      paged('get', '/timetables', 'listTimetables', TT, 'List timetables', {
        parameters: [queryParam('academicSessionId'), queryParam('termId')], response: list(ref('TimetableSummaryResponse')),
      })
      paged('post', '/timetables', 'createTimetable', TT, 'Create a timetable', {
        body: ref('CreateTimetableRequest'), response: ref('TimetableSummaryResponse'), created: true,
        responses: { 201: created(ref('TimetableSummaryResponse')) },
      })
      paged('get', '/timetables/{timetableId}', 'getTimetable', TT, 'Get a timetable', {
        parameters: [pathParam('timetableId')], response: ref('TimetableDetailResponse'),
      })
      paged('patch', '/timetables/{timetableId}', 'updateTimetable', TT, 'Rename a timetable', {
        parameters: [pathParam('timetableId')], body: ref('UpdateTimetableRequest'), response: ref('TimetableSummaryResponse'),
      })
      paged('delete', '/timetables/{timetableId}', 'deleteTimetable', TT, 'Delete a timetable', {
        parameters: [pathParam('timetableId')], responses: { 204: noContent },
      })
      paged('get', '/timetables/{timetableId}/versions', 'listTimetableVersions', TT, 'List timetable versions', {
        parameters: [pathParam('timetableId')], response: list(ref('TimetableVersionResponse')),
      })
      paged('post', '/timetables/{timetableId}/versions', 'createTimetableVersion', TT, 'Create a draft version', {
        parameters: [pathParam('timetableId')], response: ref('TimetableVersionDetailResponse'),
        responses: { 201: created(ref('TimetableVersionDetailResponse')) },
      })
      paged('get', '/timetables/{timetableId}/versions/{versionId}', 'getTimetableVersion', TT, 'Get a timetable version', {
        parameters: [pathParam('timetableId'), pathParam('versionId')], response: ref('TimetableVersionDetailResponse'),
      })
      paged('post', '/timetables/{timetableId}/versions/{versionId}/validate', 'validateTimetableVersion', TT, 'Validate a timetable version', {
        parameters: [pathParam('timetableId'), pathParam('versionId')], response: ref('ScheduleValidationResponse'),
      })
      paged('post', '/timetables/{timetableId}/versions/{versionId}/publish', 'publishTimetableVersion', TT, 'Publish a timetable version', {
        parameters: [pathParam('timetableId'), pathParam('versionId')], response: ref('TimetableVersionDetailResponse'),
      })
      paged('get', '/timetables/{timetableId}/entries', 'listTimetableEntries', TT, 'List timetable entries', {
        parameters: [pathParam('timetableId'), queryParam('versionId')], response: ref('TimetableVersionDetailResponse'),
      })
      paged('post', '/timetables/{timetableId}/entries', 'createTimetableEntry', TT, 'Add a lesson', {
        parameters: [pathParam('timetableId')], body: ref('TimetableEntryRequest'), response: ref('TimetableEntryResponse'),
        responses: { 201: created(ref('TimetableEntryResponse')) },
      })
      paged('post', '/timetables/{timetableId}/entries/bulk', 'bulkCreateTimetableEntries', TT, 'Add many lessons', {
        parameters: [pathParam('timetableId')], body: ref('BulkTimetableEntriesRequest'), response: list(ref('TimetableEntryResponse')),
        responses: { 201: created(list(ref('TimetableEntryResponse'))) },
      })
      paged('put', '/timetables/{timetableId}/entries/{entryId}', 'updateTimetableEntry', TT, 'Edit a lesson', {
        parameters: [pathParam('timetableId'), pathParam('entryId')], body: ref('TimetableEntryRequest'), response: ref('TimetableEntryResponse'),
      })
      paged('delete', '/timetables/{timetableId}/entries/{entryId}', 'deleteTimetableEntry', TT, 'Remove a lesson', {
        parameters: [pathParam('timetableId'), pathParam('entryId')], responses: { 204: noContent },
      })

      // ---------- periods ----------
      const PERIOD = 'timetable-period-controller'
      paged('get', '/timetable-periods', 'listTimetablePeriods', PERIOD, 'List periods', {
        parameters: [queryParam('includeInactive', bool)], response: list(ref('TimetablePeriodResponse')),
      })
      paged('post', '/timetable-periods', 'createTimetablePeriod', PERIOD, 'Create a period', {
        body: ref('TimetablePeriodRequest'), response: ref('TimetablePeriodResponse'),
        responses: { 201: created(ref('TimetablePeriodResponse')) },
      })
      paged('put', '/timetable-periods/{periodId}', 'updateTimetablePeriod', PERIOD, 'Edit a period', {
        parameters: [pathParam('periodId')], body: ref('TimetablePeriodRequest'), response: ref('TimetablePeriodResponse'),
      })
      paged('post', '/timetable-periods/{periodId}/deactivate', 'deactivateTimetablePeriod', PERIOD, 'Deactivate a period', {
        parameters: [pathParam('periodId')], response: ref('TimetablePeriodResponse'),
      })
      paged('post', '/timetable-periods/{periodId}/reactivate', 'reactivateTimetablePeriod', PERIOD, 'Reactivate a period', {
        parameters: [pathParam('periodId')], response: ref('TimetablePeriodResponse'),
      })

      // ---------- venues ----------
      const VENUE = 'venue-controller'
      paged('get', '/venues', 'listVenues', VENUE, 'List venues', {
        parameters: [queryParam('includeInactive', bool), queryParam('examOnly', bool)], response: list(ref('VenueResponse')),
      })
      paged('post', '/venues', 'createVenue', VENUE, 'Create a venue', {
        body: ref('VenueRequest'), response: ref('VenueResponse'),
        responses: { 201: created(ref('VenueResponse')) },
      })
      paged('put', '/venues/{venueId}', 'updateVenue', VENUE, 'Edit a venue', {
        parameters: [pathParam('venueId')], body: ref('VenueRequest'), response: ref('VenueResponse'),
      })
      paged('post', '/venues/{venueId}/deactivate', 'deactivateVenue', VENUE, 'Deactivate a venue', {
        parameters: [pathParam('venueId')], response: ref('VenueResponse'),
      })
      paged('post', '/venues/{venueId}/reactivate', 'reactivateVenue', VENUE, 'Reactivate a venue', {
        parameters: [pathParam('venueId')], response: ref('VenueResponse'),
      })

      // ---------- public settings ----------
      const SETTINGS = 'schedule-public-settings-controller'
      paged('get', '/schedule-public-settings', 'getSchedulePublicSettings', SETTINGS, 'Read public visibility settings', {
        response: ref('PublicSettingsResponse'),
      })
      paged('put', '/schedule-public-settings/timetable', 'updateTimetablePublicSettings', SETTINGS, 'Update public timetable settings', {
        body: ref('UpdatePublicSettingsRequest'), response: ref('PublicSettingsResponse'),
      })
      paged('put', '/schedule-public-settings/assessments', 'updateAssessmentPublicSettings', SETTINGS, 'Update public assessment settings', {
        body: ref('UpdatePublicSettingsRequest'), response: ref('PublicSettingsResponse'),
      })

      // ---------- personal views ----------
      const PERSONAL = 'personal-schedule-controller'
      paged('get', '/me/timetable', 'getMyTimetable', PERSONAL, 'My teaching timetable', {
        parameters: [queryParam('termId')], response: list(ref('PersonalTimetableResponse')),
      })
      paged('get', '/me/assessments', 'getMyAssessments', PERSONAL, 'Assessment sessions relevant to me', {
        parameters: [queryParam('termId'), queryParam('from', date), queryParam('to', date)],
        response: list(ref('AssessmentSessionResponse')),
      })
      paged('get', '/me/invigilation', 'getMyInvigilation', PERSONAL, 'My invigilation schedule', {
        parameters: [queryParam('from', date), queryParam('to', date)], response: list(ref('AssessmentSessionResponse')),
      })
      paged('get', '/children/{studentId}/timetable', 'getChildTimetable', PERSONAL, 'A linked child timetable', {
        parameters: [pathParam('studentId'), queryParam('termId')], response: list(ref('PersonalTimetableResponse')),
      })
      paged('get', '/children/{studentId}/assessments', 'getChildAssessments', PERSONAL, 'A linked child assessment schedule', {
        parameters: [pathParam('studentId'), queryParam('from', date), queryParam('to', date)],
        response: ref('StudentAssessmentScheduleResponse'),
      })

      // ---------- assessments ----------
      const AS = 'assessment-controller'
      paged('get', '/assessments', 'listAssessments', AS, 'List assessment events', {
        parameters: [queryParam('academicSessionId'), queryParam('termId'), queryParam('activeOnly', bool)],
        response: list(ref('AssessmentSummaryResponse')),
      })
      paged('post', '/assessments', 'createAssessment', AS, 'Create an assessment event', {
        body: ref('CreateAssessmentRequest'), response: ref('AssessmentSummaryResponse'),
        responses: { 201: created(ref('AssessmentSummaryResponse')) },
      })
      paged('get', '/assessments/{assessmentId}', 'getAssessment', AS, 'Get an assessment event', {
        parameters: [pathParam('assessmentId')], response: ref('AssessmentDetailResponse'),
      })
      paged('patch', '/assessments/{assessmentId}', 'updateAssessment', AS, 'Edit an assessment event', {
        parameters: [pathParam('assessmentId')], body: ref('UpdateAssessmentRequest'), response: ref('AssessmentSummaryResponse'),
      })
      paged('delete', '/assessments/{assessmentId}', 'deleteAssessment', AS, 'Delete an assessment event', {
        parameters: [pathParam('assessmentId')], responses: { 204: noContent },
      })
      paged('get', '/assessments/{assessmentId}/versions', 'listAssessmentVersions', AS, 'List assessment versions', {
        parameters: [pathParam('assessmentId')], response: list(ref('AssessmentVersionResponse')),
      })
      paged('post', '/assessments/{assessmentId}/versions', 'createAssessmentVersion', AS, 'Create a draft version', {
        parameters: [pathParam('assessmentId')], response: ref('AssessmentVersionDetailResponse'),
        responses: { 201: created(ref('AssessmentVersionDetailResponse')) },
      })
      paged('get', '/assessments/{assessmentId}/versions/{versionId}', 'getAssessmentVersion', AS, 'Get an assessment version', {
        parameters: [pathParam('assessmentId'), pathParam('versionId')], response: ref('AssessmentVersionDetailResponse'),
      })
      paged('post', '/assessments/{assessmentId}/versions/{versionId}/validate', 'validateAssessmentVersion', AS, 'Validate an assessment version', {
        parameters: [pathParam('assessmentId'), pathParam('versionId')], response: ref('ScheduleValidationResponse'),
      })
      paged('post', '/assessments/{assessmentId}/versions/{versionId}/publish', 'publishAssessmentVersion', AS, 'Publish an assessment version', {
        parameters: [pathParam('assessmentId'), pathParam('versionId')], response: ref('AssessmentVersionDetailResponse'),
      })
      paged('get', '/assessments/{assessmentId}/changes', 'listAssessmentChanges', AS, 'Assessment change history', {
        parameters: [pathParam('assessmentId')], response: list(ref('AssessmentChangeResponse')),
      })
      paged('get', '/assessments/{assessmentId}/sessions', 'listAssessmentSessions', AS, 'List assessment sessions', {
        parameters: [pathParam('assessmentId'), queryParam('versionId')], response: list(ref('AssessmentSessionResponse')),
      })
      paged('post', '/assessments/{assessmentId}/sessions', 'createAssessmentSession', AS, 'Add an assessment session', {
        parameters: [pathParam('assessmentId')], body: ref('AssessmentSessionRequest'), response: ref('AssessmentSessionResponse'),
        responses: { 201: created(ref('AssessmentSessionResponse')) },
      })
      paged('post', '/assessments/{assessmentId}/sessions/bulk', 'bulkCreateAssessmentSessions', AS, 'Add many assessment sessions', {
        parameters: [pathParam('assessmentId')], body: ref('BulkAssessmentSessionsRequest'), response: list(ref('AssessmentSessionResponse')),
        responses: { 201: created(list(ref('AssessmentSessionResponse'))) },
      })
      paged('put', '/assessments/{assessmentId}/sessions/{sessionId}', 'updateAssessmentSession', AS, 'Edit an assessment session', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], body: ref('AssessmentSessionRequest'), response: ref('AssessmentSessionResponse'),
      })
      paged('delete', '/assessments/{assessmentId}/sessions/{sessionId}', 'deleteAssessmentSession', AS, 'Remove an assessment session', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], responses: { 204: noContent },
      })
      paged('get', '/assessments/{assessmentId}/sessions/{sessionId}/candidates', 'listAssessmentCandidates', AS, 'List session candidates', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], response: list(ref('AssessmentCandidateResponse')),
      })
      paged('post', '/assessments/{assessmentId}/sessions/{sessionId}/candidates', 'allocateAssessmentCandidates', AS, 'Allocate session candidates', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], body: ref('CandidateAllocationRequest'), response: list(ref('AssessmentCandidateResponse')),
      })
      paged('delete', '/assessments/{assessmentId}/sessions/{sessionId}/candidates/{candidateId}', 'removeAssessmentCandidate', AS, 'Remove a candidate', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId'), pathParam('candidateId')], responses: { 204: noContent },
      })
      paged('get', '/assessments/{assessmentId}/sessions/{sessionId}/invigilators', 'listAssessmentInvigilators', AS, 'List session invigilators', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], response: list(ref('AssessmentInvigilatorResponse')),
      })
      paged('post', '/assessments/{assessmentId}/sessions/{sessionId}/invigilators', 'assignAssessmentInvigilator', AS, 'Assign an invigilator', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId')], body: ref('AssessmentInvigilatorRequest'), response: list(ref('AssessmentInvigilatorResponse')),
      })
      paged('delete', '/assessments/{assessmentId}/sessions/{sessionId}/invigilators/{invigilatorId}', 'removeAssessmentInvigilator', AS, 'Remove an invigilator', {
        parameters: [pathParam('assessmentId'), pathParam('sessionId'), pathParam('invigilatorId')], responses: { 204: noContent },
      })

      // ---------- public read-only views ----------
      const PUBLIC = 'public-schedule-controller'
      paged('get', '/public/timetable', 'getPublicTimetable', PUBLIC, 'Public timetable', {
        parameters: [queryParam('branchId'), queryParam('termId')], response: ref('PublicTimetableResponse'),
      })
      paged('get', '/public/assessments', 'getPublicAssessments', PUBLIC, 'Public assessment schedule', {
        parameters: [queryParam('branchId'), queryParam('termId'), queryParam('from', date), queryParam('to', date)],
        response: ref('PublicAssessmentResponse'),
      })

      return true
    },
  },
  {
    name: 'Two-factor authentication: login challenge, second step and self-service endpoints',
    apply(schemas, paths) {
      // Login returns either the token pair or a challenge. Both sets of fields are optional in the contract;
      // the client narrows on `requiresTwoFactor`, which the backend sets to true only for the challenge.
      const loginResponse = schemas.LoginResponse
      if (loginResponse?.properties && !loginResponse.properties.requiresTwoFactor) {
        Object.assign(loginResponse.properties, {
          requiresTwoFactor: { type: 'boolean' },
          challengeToken: { type: 'string' },
          expiresIn: { type: 'integer', format: 'int64' },
        })
      }
      // Already exported by a later backend build.
      if (paths['/auth/2fa/status']?.get) return false

      const str = { type: 'string' }
      const int = { type: 'integer', format: 'int32' }
      const long = { type: 'integer', format: 'int64' }
      const bool = { type: 'boolean' }
      const list = (items) => ({ type: 'array', items })
      const object = (properties, required) => ({ type: 'object', properties, ...(required ? { required } : {}) })
      const ok = (schema) => ({ description: 'OK', content: { 'application/json': { schema } } })
      const jsonBody = (schema) => ({ required: true, content: { 'application/json': { schema } } })

      schemas.TwoFactorLoginRequest = object({ challengeToken: str, code: str }, ['challengeToken', 'code'])
      schemas.TwoFactorCodeRequest = object({ code: str }, ['code'])
      schemas.TwoFactorDisableRequest = object({ password: str, code: str }, ['password', 'code'])
      schemas.TwoFactorStatusResponse = object({
        enabled: bool,
        pendingEnrollment: bool,
        enabledAt: { type: 'string', format: 'date-time' },
        recoveryCodesRemaining: int,
        enrollmentRequired: bool,
      })
      schemas.TwoFactorSetupResponse = object({ secret: str, otpauthUri: str, issuer: str, account: str, expiresIn: long })
      schemas.TwoFactorRecoveryCodesResponse = object({ recoveryCodes: list(str) })

      const T = 'two-factor-auth-controller'
      paths['/auth/2fa/login'] = {
        post: {
          tags: [T], operationId: 'completeTwoFactorLogin',
          requestBody: jsonBody(ref('TwoFactorLoginRequest')),
          responses: {
            200: ok(ref('LoginResponse')),
            401: { description: 'Wrong or expired code, dead challenge, or too many attempts' },
            429: { description: 'Too many attempts' },
          },
        },
      }
      paths['/auth/2fa/status'] = {
        get: { tags: [T], operationId: 'getTwoFactorStatus', responses: { 200: ok(ref('TwoFactorStatusResponse')) } },
      }
      paths['/auth/2fa/setup'] = {
        post: {
          tags: [T], operationId: 'setupTwoFactor',
          responses: { 200: ok(ref('TwoFactorSetupResponse')), 409: { description: 'Two-factor authentication is already enabled' } },
        },
      }
      paths['/auth/2fa/confirm'] = {
        post: {
          tags: [T], operationId: 'confirmTwoFactor',
          requestBody: jsonBody(ref('TwoFactorCodeRequest')),
          responses: {
            200: ok(ref('TwoFactorRecoveryCodesResponse')),
            409: { description: 'Two-factor authentication is already enabled' },
          },
        },
      }
      paths['/auth/2fa/recovery-codes'] = {
        post: {
          tags: [T], operationId: 'regenerateTwoFactorRecoveryCodes',
          requestBody: jsonBody(ref('TwoFactorCodeRequest')),
          responses: { 200: ok(ref('TwoFactorRecoveryCodesResponse')) },
        },
      }
      paths['/auth/2fa/disable'] = {
        post: {
          tags: [T], operationId: 'disableTwoFactor',
          requestBody: jsonBody(ref('TwoFactorDisableRequest')),
          responses: { 204: { description: 'Two-factor authentication disabled' } },
        },
      }
      return true
    },
  },
  {
    name: 'Assignment Management & Tracking (staff roster tracking and parent visibility)',
    apply(schemas, paths) {
      if (paths['/assignments']?.get) return false
      const ok = (schema) => ({ description: 'OK', content: { 'application/json': { schema } } })
      const jsonBody = (schema) => ({ required: true, content: { 'application/json': { schema } } })
      const p = (name, where = 'query', required = false) => ({ name, in: where, required, schema: where === 'path' ? { type: 'string', format: 'uuid' } : { type: 'string' } })
      const uuid = (name, where = 'query', required = false) => ({ name, in: where, required, schema: { type: 'string', format: 'uuid' } })
      const T = 'assignments-controller'
      const arr = (name) => ({ type: 'array', items: ref(name) })

      Object.assign(schemas, {
        AssignmentSummaryResponse: { type: 'object', properties: {
          id: { type: 'string', format: 'uuid' }, title: { type: 'string' }, assignmentType: { type: 'string' }, audience: { type: 'string' },
          status: { type: 'string' }, subjectName: { type: 'string', nullable: true }, branchName: { type: 'string', nullable: true },
          createdByName: { type: 'string', nullable: true }, assignedDate: { type: 'string', format: 'date' }, dueDate: { type: 'string', format: 'date', nullable: true },
          allottedMarks: { type: 'number', nullable: true }, recipientCount: { type: 'integer' }, submittedCount: { type: 'integer' },
          publishedAt: { type: 'string', format: 'date-time', nullable: true }, createdAt: { type: 'string', format: 'date-time' } } },
        AssignmentTargetResponse: { type: 'object', properties: {
          id: { type: 'string', format: 'uuid' }, targetType: { type: 'string' }, targetId: { type: 'string', format: 'uuid' }, targetLabel: { type: 'string' } } },
        AssignmentAttachmentResponse: { type: 'object', properties: {
          assetId: { type: 'string', format: 'uuid' }, fileName: { type: 'string' }, contentType: { type: 'string' }, sizeBytes: { type: 'integer', format: 'int64' } } },
        AssignmentDetailResponse: { type: 'object', properties: {
          id: { type: 'string', format: 'uuid' }, title: { type: 'string' }, description: { type: 'string', nullable: true },
          assignmentType: { type: 'string' }, audience: { type: 'string' }, status: { type: 'string' },
          academicSessionId: { type: 'string', format: 'uuid' }, academicSessionName: { type: 'string' },
          subjectId: { type: 'string', format: 'uuid', nullable: true }, subjectName: { type: 'string', nullable: true },
          branchId: { type: 'string', format: 'uuid', nullable: true }, branchName: { type: 'string', nullable: true },
          createdByName: { type: 'string', nullable: true }, assignedDate: { type: 'string', format: 'date' },
          dueDate: { type: 'string', format: 'date', nullable: true }, allottedMarks: { type: 'number', nullable: true },
          publishedAt: { type: 'string', format: 'date-time', nullable: true }, recipientCount: { type: 'integer' },
          targets: arr('AssignmentTargetResponse'), attachments: arr('AssignmentAttachmentResponse') } },
        AssignmentRosterEntryResponse: { type: 'object', properties: {
          studentProfileId: { type: 'string', format: 'uuid' }, admissionNumber: { type: 'string', nullable: true },
          firstName: { type: 'string' }, lastName: { type: 'string' }, classSectionName: { type: 'string', nullable: true },
          status: { type: 'string' }, awardedScore: { type: 'number', nullable: true }, feedback: { type: 'string', nullable: true },
          recordedBy: { type: 'string', format: 'uuid', nullable: true }, recordedByName: { type: 'string', nullable: true },
          recordedAt: { type: 'string', format: 'date-time', nullable: true } } },
        AssignmentStatsResponse: { type: 'object', properties: {
          total: { type: 'integer', format: 'int64' }, submitted: { type: 'integer', format: 'int64' }, pending: { type: 'integer', format: 'int64' },
          completionPercentage: { type: 'integer' }, averageAwardedScore: { type: 'number', nullable: true } } },
        AssignmentOverviewResponse: { type: 'object', properties: {
          total: { type: 'integer', format: 'int64' }, drafts: { type: 'integer', format: 'int64' }, published: { type: 'integer', format: 'int64' },
          archived: { type: 'integer', format: 'int64' }, recipients: { type: 'integer', format: 'int64' },
          submitted: { type: 'integer', format: 'int64' }, pending: { type: 'integer', format: 'int64' } } },
        ParentAssignmentResponse: { type: 'object', properties: {
          id: { type: 'string', format: 'uuid' }, title: { type: 'string' }, description: { type: 'string', nullable: true },
          assignmentType: { type: 'string' }, subjectName: { type: 'string', nullable: true }, issuerName: { type: 'string', nullable: true },
          assignedDate: { type: 'string', format: 'date' }, dueDate: { type: 'string', format: 'date', nullable: true },
          allottedMarks: { type: 'number', nullable: true }, status: { type: 'string' }, completionStatus: { type: 'string' },
          awardedScore: { type: 'number', nullable: true }, feedback: { type: 'string', nullable: true },
          recordedAt: { type: 'string', format: 'date-time', nullable: true }, studentProfileId: { type: 'string', format: 'uuid' },
          attachments: arr('AssignmentAttachmentResponse') } },
        CreateAssignmentRequest: { type: 'object', required: ['title', 'assignmentType', 'audience', 'academicSessionId', 'assignedDate'], properties: {
          title: { type: 'string' }, description: { type: 'string', nullable: true }, assignmentType: { type: 'string', enum: ['HOMEWORK', 'CLASSWORK', 'PROJECT', 'HOLIDAY_PROJECT', 'RESEARCH', 'REVISION', 'OTHER'] },
          audience: { type: 'string', enum: ['SCHOOL', 'BRANCH', 'CLASS', 'CLASS_SECTION', 'SUBJECT', 'CLASS_SECTIONS', 'STUDENTS'] },
          branchId: { type: 'string', format: 'uuid', nullable: true }, classId: { type: 'string', format: 'uuid', nullable: true },
          classSectionIds: { type: 'array', items: { type: 'string', format: 'uuid' } }, subjectId: { type: 'string', format: 'uuid', nullable: true },
          studentIds: { type: 'array', items: { type: 'string', format: 'uuid' } }, academicSessionId: { type: 'string', format: 'uuid' },
          assignedDate: { type: 'string', format: 'date' }, dueDate: { type: 'string', format: 'date', nullable: true },
          allottedMarks: { type: 'number', nullable: true }, attachmentAssetIds: { type: 'array', items: { type: 'string', format: 'uuid' } } } },
        RecordCompletionRequest: { type: 'object', required: ['status'], properties: {
          status: { type: 'string', enum: ['PENDING', 'SUBMITTED'] }, awardedScore: { type: 'number', nullable: true }, feedback: { type: 'string', nullable: true } } },
      })
      schemas.UpdateAssignmentRequest = schemas.CreateAssignmentRequest

      const id = uuid('id', 'path', true)
      const studentId = uuid('studentId', 'path', true)
      const assetId = uuid('assetId', 'path', true)
      const childParam = uuid('childStudentProfileId', 'query', true)
      paths['/assignments'] = {
        get: { tags: [T], operationId: 'listAssignments', parameters: [
          { name: 'page', in: 'query', schema: { type: 'integer', default: 0 } }, { name: 'size', in: 'query', schema: { type: 'integer', default: 20 } },
          p('status'), p('type'), p('audience'), uuid('academicSessionId'), p('search'), { name: 'includeArchived', in: 'query', schema: { type: 'boolean', default: false } } ],
          responses: { 200: ok(ref('AssignmentSummaryResponse')) } },
        post: { tags: [T], operationId: 'createAssignment', requestBody: jsonBody(ref('CreateAssignmentRequest')),
          responses: { 201: ok(ref('AssignmentDetailResponse')) } },
      }
      paths['/assignments/reports/overview'] = { get: { tags: [T], operationId: 'getAssignmentOverview', responses: { 200: ok(ref('AssignmentOverviewResponse')) } } }
      paths['/assignments/{id}'] = {
        get: { tags: [T], operationId: 'getAssignment', parameters: [id], responses: { 200: ok(ref('AssignmentDetailResponse')) } },
        put: { tags: [T], operationId: 'updateAssignment', parameters: [id], requestBody: jsonBody(ref('UpdateAssignmentRequest')),
          responses: { 200: ok(ref('AssignmentDetailResponse')) } },
      }
      paths['/assignments/{id}/publish'] = { post: { tags: [T], operationId: 'publishAssignment', parameters: [id], responses: { 200: ok(ref('AssignmentDetailResponse')) } } }
      paths['/assignments/{id}/archive'] = { post: { tags: [T], operationId: 'archiveAssignment', parameters: [id], responses: { 204: { description: 'Archived' } } } }
      paths['/assignments/{id}/roster'] = { get: { tags: [T], operationId: 'getAssignmentRoster', parameters: [id,
          { name: 'page', in: 'query', schema: { type: 'integer', default: 0 } }, { name: 'size', in: 'query', schema: { type: 'integer', default: 50 } },
          p('status'), p('search')], responses: { 200: ok(ref('AssignmentRosterEntryResponse')) } } }
      paths['/assignments/{id}/stats'] = { get: { tags: [T], operationId: 'getAssignmentStats', parameters: [id], responses: { 200: ok(ref('AssignmentStatsResponse')) } } }
      paths['/assignments/{id}/tracking/{studentId}'] = { patch: { tags: [T], operationId: 'recordAssignmentCompletion', parameters: [id, studentId],
          requestBody: jsonBody(ref('RecordCompletionRequest')), responses: { 200: ok(ref('AssignmentRosterEntryResponse')) } } }
      paths['/assignments/{id}/attachments/{assetId}/content'] = { get: { tags: [T], operationId: 'downloadAssignmentAttachment', parameters: [id, assetId],
          responses: { 200: { description: 'File bytes', content: { 'application/octet-stream': { schema: { type: 'string', format: 'binary' } } } } } } }
      paths['/parents/me/assignments'] = { get: { tags: ['parent-assignment-controller'], operationId: 'listParentAssignments', parameters: [childParam],
          responses: { 200: ok(arr('ParentAssignmentResponse')) } } }
      paths['/parents/me/assignments/{assignmentId}'] = { get: { tags: ['parent-assignment-controller'], operationId: 'getParentAssignment', parameters: [childParam, uuid('assignmentId', 'path', true)],
          responses: { 200: ok(ref('ParentAssignmentResponse')) } } }
      paths['/parents/me/assignments/{assignmentId}/attachments/{assetId}/content'] = { get: { tags: ['parent-assignment-controller'], operationId: 'downloadParentAssignmentAttachment', parameters: [childParam, uuid('assignmentId', 'path', true), assetId],
          responses: { 200: { description: 'File bytes', content: { 'application/octet-stream': { schema: { type: 'string', format: 'binary' } } } } } } }
      return true
    },
  },
  {
    name: 'Fee-based report-card access policy: feeCategory, checkout return context, and summary redaction fields',
    apply(schemas) {
      let changed = false
      const catProp = { type: 'string', enum: ['SCHOOL_FEES', 'OTHER_FEES'] }
      for (const name of ['FeeStructureRequest', 'FeeStructureUpdateRequest', 'FeeStructureResponse', 'StudentBillResponse']) {
        const s = schemas[name]
        if (s?.properties && !s.properties.feeCategory) {
          s.properties.feeCategory = catProp
          changed = true
        }
      }
      const checkout = schemas.PaystackCheckoutRequest
      if (checkout?.properties && !checkout.properties.returnTo) {
        checkout.properties.returnTo = { type: 'string' }
        checkout.properties.termId = { type: 'string', format: 'uuid' }
        changed = true
      }
      const summary = schemas.ParentChildSummaryResponse
      if (summary?.properties && !summary.properties.reportAccessRestricted) {
        summary.properties.reportAccessRestricted = { type: 'boolean' }
        summary.properties.reportRestrictionReason = { type: 'string' }
        changed = true
      }
      const org = schemas.OrganizationResponse
      if (org?.properties && !org.properties.lifecycleStatus) {
        Object.assign(org.properties, {
          lifecycleStatus: { type: 'string', enum: ['ACTIVE', 'PENDING_DELETION'] },
          deletionRequestedAt: { type: 'string', format: 'date-time' },
          deletionScheduledFor: { type: 'string', format: 'date-time' },
          deletionReason: { type: 'string' },
        })
        changed = true
      }
      const pubCfg = schemas.PublicConfigResponse
      if (pubCfg?.properties && !pubCfg.properties.theme) {
        schemas.PlatformThemeResponse ??= {
          type: 'object',
          required: ['productName', 'primaryColor', 'accentColor', 'secondaryColor', 'backgroundColor', 'sidebarColor', 'fontFamily'],
          properties: {
            productName: { type: 'string' },
            primaryColor: { type: 'string' },
            accentColor: { type: 'string' },
            secondaryColor: { type: 'string' },
            backgroundColor: { type: 'string' },
            sidebarColor: { type: 'string' },
            fontFamily: { type: 'string' },
          },
        }
        pubCfg.properties.theme = ref('PlatformThemeResponse')
        changed = true
      }
      return changed
    },
  },
  {
    name: 'Per-form accessMode, audienceMode, targetRoles, FormRoleSummaryResponse and GET /forms/audience-roles',
    apply(schemas, paths) {
      let changed = false
      const accessEnum = { type: 'string', enum: ['PUBLIC', 'PRIVATE'] }
      const audienceEnum = { type: 'string', enum: ['ALL', 'SELECTED'] }
      if (!schemas.FormRoleSummaryResponse) {
        schemas.FormRoleSummaryResponse = {
          type: 'object',
          properties: {
            id: { type: 'string', format: 'uuid' },
            name: { type: 'string' },
            description: { type: 'string' },
            systemRole: { type: 'boolean' },
          },
        }
        changed = true
      }
      for (const name of ['FormCreateRequest', 'FormUpdateRequest']) {
        const s = schemas[name]
        if (s?.properties && !s.properties.accessMode) {
          s.properties.accessMode = accessEnum
          s.properties.audienceMode = audienceEnum
          s.properties.targetRoleIds = arrayOf({ type: 'string', format: 'uuid' })
          changed = true
        }
      }
      for (const name of ['FormResponse', 'FormSummaryResponse']) {
        const s = schemas[name]
        if (s?.properties && !s.properties.accessMode) {
          s.properties.accessMode = accessEnum
          s.properties.audienceMode = audienceEnum
          s.properties.targetRoles = arrayOf(ref('FormRoleSummaryResponse'))
          changed = true
        }
      }
      if (!paths['/forms/audience-roles']?.get) {
        paths['/forms/audience-roles'] = {
          get: {
            tags: ['form-controller'],
            operationId: 'listAudienceRoles',
            responses: {
              '200': {
                description: 'OK',
                content: { '*/*': { schema: arrayOf(ref('FormRoleSummaryResponse')) } },
              },
            },
          },
        }
        changed = true
      }
      return changed
    },
  },
  {
    name: 'Platform and per-school pre-loader configuration in PublicConfigResponse and BrandingConfig',
    apply(schemas) {
      let changed = false
      if (!schemas.PlatformPreloaderResponse) {
        schemas.PlatformPreloaderResponse = {
          type: 'object',
          required: ['enabled', 'name', 'tagline', 'variant', 'showProgressBar', 'transitionOnRouteChange'],
          properties: {
            enabled: { type: 'boolean' },
            name: { type: 'string' },
            tagline: { type: 'string' },
            variant: { type: 'string' },
            showProgressBar: { type: 'boolean' },
            transitionOnRouteChange: { type: 'boolean' },
            accentColor: { type: 'string' },
          },
        }
        changed = true
      }
      if (!schemas.SchoolPreloaderConfigResponse) {
        schemas.SchoolPreloaderConfigResponse = {
          type: 'object',
          properties: {
            mode: { type: 'string' },
            name: { type: 'string' },
            tagline: { type: 'string' },
            variant: { type: 'string' },
            accentColor: { type: 'string' },
            showSchoolLogo: { type: 'boolean' },
            showProgressBar: { type: 'boolean' },
            transitionOnRouteChange: { type: 'boolean' },
            schoolLogo: { type: 'string' },
            schoolName: { type: 'string' },
          },
        }
        changed = true
      }
      if (!schemas.PreloaderConfig) {
        schemas.PreloaderConfig = {
          type: 'object',
          properties: {
            mode: { type: 'string' },
            name: { type: 'string' },
            tagline: { type: 'string' },
            variant: { type: 'string' },
            accentColor: { type: 'string' },
            showSchoolLogo: { type: 'boolean' },
            showProgressBar: { type: 'boolean' },
            transitionOnRouteChange: { type: 'boolean' },
          },
        }
        changed = true
      }
      const pubCfg = schemas.PublicConfigResponse
      if (pubCfg?.properties && !pubCfg.properties.preloader) {
        pubCfg.properties.preloader = ref('PlatformPreloaderResponse')
        pubCfg.properties.schoolPreloader = ref('SchoolPreloaderConfigResponse')
        changed = true
      }
      const branding = schemas.BrandingConfig
      if (branding?.properties && !branding.properties.preloader) {
        branding.properties.preloader = ref('PreloaderConfig')
        changed = true
      }
      return changed
    },
  },
]
for (const change of PENDING) console.log(`${change.apply(spec.components.schemas, spec.paths) ? 'applied pending contract change' : 'already in contract, skipped'}: ${change.name}`)
// Springdoc de-duplicates operation names by numbering them (update, update_1, update_2 ...) in code order, so adding one
// endpoint anywhere renames the generated hooks of unrelated ones. Every name that more than one operation shares is
// given its controller's name instead (updateRole, deleteAttendance), which does not move when endpoints are added.
{
  const base = (id) => id.replace(/_\d+$/, '')
  const pascal = (tag) => tag.replace(/-controller$/, '').split('-').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join('')
  const all = []
  for (const [path, item] of Object.entries(spec.paths)) for (const [method, o] of Object.entries(item)) if (o?.operationId) all.push({ path, method, o })
  const groups = new Map()
  for (const x of all) groups.set(base(x.o.operationId), [...(groups.get(base(x.o.operationId)) ?? []), x])
  for (const [b, members] of groups) if (members.length > 1) for (const x of members) x.o.operationId = b + pascal(x.o.tags?.[0] ?? 'general')
  // A name that was handed out before is kept. Otherwise a new endpoint sharing a bare name (a second "publish", say) would
  // rename the hook of the one that already had it and break every import of it.
  let previous = {}
  try { previous = JSON.parse(readFileSync('openapi/operation-ids.json', 'utf8')) } catch { /* first run */ }
  for (const x of all) { const kept = previous[`${x.method.toUpperCase()} ${x.path}`]; if (kept) x.o.operationId = kept }
  const ids = all.map((x) => x.o.operationId)
  const dup = ids.filter((id, i) => ids.indexOf(id) !== i)
  if (dup.length) throw new Error(`operation names are still not unique: ${[...new Set(dup)].join(', ')}`)
  writeFileSync('openapi/operation-ids.json', JSON.stringify(Object.fromEntries(all.map((x) => [`${x.method.toUpperCase()} ${x.path}`, x.o.operationId])), null, 1))
}
spec.servers = [{ url: '/' }]
// openapi.yaml puts a stray "name" on an http bearer scheme, which is invalid for http schemes.
for (const scheme of Object.values(spec.components?.securitySchemes ?? {})) {
  if (scheme.type === 'http') delete scheme.name
}
writeFileSync('openapi/derived.json', JSON.stringify(spec))
console.log(`derived spec written: ${count} operations`)

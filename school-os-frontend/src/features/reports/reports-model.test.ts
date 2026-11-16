import { describe, expect, it } from 'vitest'
import { emptyJob, hasQueued, isFileReady, jobSchema, prettyText, reportFileName, statusLabel, statusTone, toJobRequest } from './reports-model'

describe('report jobs', () => {
  it('names each status in plain words', () => {
    expect(statusLabel('COMPLETED')).toBe('Ready')
    expect(statusLabel('QUEUED')).toBe('Queued')
    expect(statusLabel('FAILED')).toBe('Failed')
    expect(statusLabel(undefined)).toBe('Unknown')
    expect(statusLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
    expect(statusTone('COMPLETED')).toBe('ok')
    expect(statusTone('FAILED')).toBe('danger')
    expect(statusTone('QUEUED')).toBe('warn')
  })
  it('offers a file only for a finished job', () => {
    expect(isFileReady({ status: 'COMPLETED' })).toBe(true)
    expect(isFileReady({ status: 'QUEUED' })).toBe(false)
    expect(isFileReady({ status: 'FAILED' })).toBe(false)
    expect(isFileReady({})).toBe(false)
  })
  it('keeps checking only while something is queued', () => {
    expect(hasQueued([{ status: 'COMPLETED' }, { status: 'QUEUED' }])).toBe(true)
    expect(hasQueued([{ status: 'COMPLETED' }, { status: 'FAILED' }])).toBe(false)
    expect(hasQueued(undefined)).toBe(false)
    expect(hasQueued([])).toBe(false)
  })
  it('requires a report type and trims what is sent', () => {
    expect(jobSchema.safeParse(emptyJob).success).toBe(false)
    expect(jobSchema.safeParse({ reportType: '   ', parameters: '' }).success).toBe(false)
    expect(jobSchema.safeParse({ reportType: 'A', parameters: '' }).success).toBe(true)
    expect(toJobRequest({ reportType: ' Term summary ', parameters: '  ' })).toEqual({ reportType: 'Term summary', parameters: undefined })
    expect(toJobRequest({ reportType: 'X', parameters: ' term=1 ' })).toEqual({ reportType: 'X', parameters: 'term=1' })
  })
  it('makes a safe file name from the report type', () => {
    expect(reportFileName('Attendance summary')).toBe('report-attendance-summary')
    expect(reportFileName('  ../Fees & Dues!! ')).toBe('report-fees-dues')
    expect(reportFileName('')).toBe('report')
    expect(reportFileName(undefined)).toBe('report')
  })
  it('lays out JSON parameters and leaves anything else alone', () => {
    expect(prettyText('{"term":1}')).toBe('{\n  "term": 1\n}')
    expect(prettyText('term=1')).toBe('term=1')
    expect(prettyText('{not json')).toBe('{not json')
    expect(prettyText(undefined)).toBe('')
  })
})

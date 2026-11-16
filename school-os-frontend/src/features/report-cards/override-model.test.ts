import { describe, expect, it } from 'vitest'
import { overrideSchema, overrideToForm, toOverrideRequest } from './override-model'

const good = { totalScore: '540', averageScore: '67.5', position: '', teacherRemark: '', principalRemark: '', reason: 'Score sheet was mis-keyed' }

describe('result override form', () => {
  it('accepts the required boxes and a reason', () => {
    expect(overrideSchema.safeParse(good).success).toBe(true)
    expect(overrideSchema.safeParse({ ...good, position: '3' }).success).toBe(true)
  })
  it('needs numbers for the total and the average', () => {
    expect(overrideSchema.safeParse({ ...good, totalScore: '' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, totalScore: 'abc' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, totalScore: '-1' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, averageScore: '' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, averageScore: '12.5' }).success).toBe(true)
  })
  it('needs a reason', () => {
    expect(overrideSchema.safeParse({ ...good, reason: '   ' }).success).toBe(false)
  })
  it('takes a position from 1 as a whole number, or none', () => {
    expect(overrideSchema.safeParse({ ...good, position: '0' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, position: '2.5' }).success).toBe(false)
    expect(overrideSchema.safeParse({ ...good, position: '' }).success).toBe(true)
  })
  it('starts from the report card and leaves the reason empty', () => {
    expect(overrideToForm({ totalScore: 540, averageScore: 67.5, position: 3, teacherRemark: 'Good', principalRemark: undefined })).toEqual({
      totalScore: '540', averageScore: '67.5', position: '3', teacherRemark: 'Good', principalRemark: '', reason: '',
    })
    expect(overrideToForm({})).toEqual({ totalScore: '', averageScore: '', position: '', teacherRemark: '', principalRemark: '', reason: '' })
  })
  it('sends numbers, and leaves empty optional boxes out', () => {
    expect(toOverrideRequest(good)).toEqual({ totalScore: 540, averageScore: 67.5, position: undefined, teacherRemark: undefined, principalRemark: undefined, reason: 'Score sheet was mis-keyed' })
    expect(toOverrideRequest({ ...good, position: '2', teacherRemark: ' Well done ', reason: ' typo ' })).toMatchObject({ position: 2, teacherRemark: 'Well done', reason: 'typo' })
  })
})

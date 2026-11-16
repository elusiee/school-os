import { describe, expect, it } from 'vitest'
import { buildColumns, flattenMetrics, formatScore, humanizeKey, ordinal, scoreFor, teacherNameOf } from './model'

describe('report card model', () => {
  it.each([[1, '1st'], [2, '2nd'], [3, '3rd'], [4, '4th'], [11, '11th'], [12, '12th'], [13, '13th'], [21, '21st'], [102, '102nd'], [111, '111th']])('ordinal %i', (n, out) => expect(ordinal(n)).toBe(out))
  it('humanizes keys', () => { expect(humanizeKey('classAverage')).toBe('Class average'); expect(humanizeKey('Punctuality')).toBe('Punctuality'); expect(humanizeKey('class_highest-score')).toBe('Class highest score') })
  it('formats scores without trailing zeros', () => { expect(formatScore(72)).toBe('72'); expect(formatScore(72.5)).toBe('72.5'); expect(formatScore(72.456)).toBe('72.46'); expect(formatScore(null)).toBe('-') })

  describe('flattenMetrics', () => {
    it('renders any keys generically', () => expect(flattenMetrics({ Punctuality: 'Excellent', classAverage: 61.234 })).toEqual([{ label: 'Punctuality', value: 'Excellent' }, { label: 'Class average', value: '61.23' }]))
    it('handles empty, null and missing maps', () => { expect(flattenMetrics({})).toEqual([]); expect(flattenMetrics(null)).toEqual([]); expect(flattenMetrics(undefined)).toEqual([]) })
    it('drops empty values but keeps zero and false', () => expect(flattenMetrics({ a: '', b: null, c: 0, d: false })).toEqual([{ label: 'C', value: '0' }, { label: 'D', value: 'No' }]))
    it('flattens nested objects and arrays', () => expect(flattenMetrics({ class: { highest: 90, lowest: 20 }, tags: ['a', 'b'] })).toEqual([{ label: 'Class › Highest', value: '90' }, { label: 'Class › Lowest', value: '20' }, { label: 'Tags', value: 'a, b' }]))
  })

  it('builds one column per assessment, in first-seen order', () => {
    const subjects = [
      { subjectName: 'Maths', items: [{ itemName: 'CA 1', weightPercentage: 20, scoreEarned: 15 }, { itemName: 'Exam', weightPercentage: 60, scoreEarned: 50 }] },
      { subjectName: 'English', items: [{ itemName: 'Exam', scoreEarned: 40 }, { itemName: 'Project', weightPercentage: 20, scoreEarned: 18 }] },
    ]
    expect(buildColumns(subjects).map((c) => c.name)).toEqual(['CA 1', 'Exam', 'Project'])
    expect(buildColumns(subjects)[1].weight).toBe(60)
    expect(scoreFor(subjects[1], 'CA 1')).toBeUndefined()
    expect(scoreFor(subjects[1], 'Exam')?.scoreEarned).toBe(40)
  })

  it('reads the class teacher, and tolerates a class with none', () => {
    expect(teacherNameOf({ classTeacherName: ' Mrs Bello ' })).toBe('Mrs Bello')
    expect(teacherNameOf({})).toBe('')
    expect(teacherNameOf({ classTeacherName: null })).toBe('')
    expect(teacherNameOf(null)).toBe('')
  })
})

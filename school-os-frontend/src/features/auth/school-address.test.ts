import { beforeEach, describe, expect, it } from 'vitest'
import { forgetSchool, parseSchoolAddress, readRecentSchools, rememberSchool, schoolDisplayName } from './school-address'

describe('parseSchoolAddress', () => {
  it('keeps a good address as it is', () => expect(parseSchoolAddress('st-marys-college')).toBe('st-marys-college'))
  it('turns a typed name into an address', () => {
    expect(parseSchoolAddress("St. Mary's College")).toBe('st-marys-college')
    expect(parseSchoolAddress('  Greenwich   Academy ')).toBe('greenwich-academy')
    expect(parseSchoolAddress('ABC School')).toBe('abc-school')
  })
  it('takes the school out of a pasted link', () => {
    expect(parseSchoolAddress('https://app.example.com/st-marys-college/login')).toBe('st-marys-college')
    expect(parseSchoolAddress('app.example.com/st-marys-college')).toBe('st-marys-college')
    expect(parseSchoolAddress('http://localhost:5173/st-marys-college/dashboard?x=1')).toBe('st-marys-college')
    expect(parseSchoolAddress('/st-marys-college/login')).toBe('st-marys-college')
  })
  it('gives nothing back when there is nothing usable', () => {
    for (const bad of ['', '   ', '///', '!!!', 'https://app.example.com']) expect(parseSchoolAddress(bad), bad).toBe('')
  })
})

describe('schoolDisplayName', () => {
  it('reads an address as a name', () => expect(schoolDisplayName('st-marys-college')).toBe('St Marys College'))
})

describe('recent schools', () => {
  beforeEach(() => window.localStorage.clear())
  it('starts empty', () => expect(readRecentSchools()).toEqual([]))
  it('puts the latest school first and does not repeat one', () => {
    rememberSchool('alpha'); rememberSchool('beta'); rememberSchool('alpha')
    expect(readRecentSchools()).toEqual(['alpha', 'beta'])
  })
  it('keeps only the five most recent', () => {
    for (const s of ['a', 'b', 'c', 'd', 'e', 'f']) rememberSchool(s)
    expect(readRecentSchools()).toEqual(['f', 'e', 'd', 'c', 'b'])
  })
  it('folds case and ignores anything that is not an address', () => {
    rememberSchool('Alpha'); rememberSchool('not an address'); rememberSchool('')
    expect(readRecentSchools()).toEqual(['alpha'])
  })
  it('forgets one school', () => {
    rememberSchool('alpha'); rememberSchool('beta'); forgetSchool('ALPHA')
    expect(readRecentSchools()).toEqual(['beta'])
  })
  it('survives damaged storage', () => {
    window.localStorage.setItem('aula:schools', '{oops')
    expect(readRecentSchools()).toEqual([])
    window.localStorage.setItem('aula:schools', JSON.stringify(['ok', 5, 'bad one', null]))
    expect(readRecentSchools()).toEqual(['ok'])
  })
})

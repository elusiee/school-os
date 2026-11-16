/**
 * Who a message or announcement can be addressed to. The backend stores the role name upper-cased and matches it
 * against the reader's role, so these are the school's system role names with plain labels.
 */
export const AUDIENCES: { value: string; label: string }[] = [
  { value: 'PARENT', label: 'Parents' },
  { value: 'TEACHER', label: 'Teachers' },
  { value: 'CLASS_TEACHER', label: 'Class teachers' },
  { value: 'ACCOUNTANT', label: 'Accountants' },
  { value: 'PRINCIPAL', label: 'Principals' },
  { value: 'VICE_PRINCIPAL', label: 'Vice principals' },
  { value: 'SCHOOL_ADMINISTRATOR', label: 'Administrators' },
  { value: 'FRONT_DESK', label: 'Front desk' },
  { value: 'LIBRARIAN', label: 'Librarians' },
  { value: 'HR_MANAGER', label: 'HR managers' },
  { value: 'STUDENT', label: 'Students' },
]
export const audienceLabel = (role?: string | null) => (role ? AUDIENCES.find((a) => a.value === role.toUpperCase())?.label ?? role : 'Everyone')

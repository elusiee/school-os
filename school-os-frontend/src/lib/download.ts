import { api } from '@/lib/api/client'

const EXT: Record<string, string> = {
  'text/csv': '.csv', 'application/pdf': '.pdf',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': '.xlsx', 'application/vnd.ms-excel': '.xls',
}

/** Fetch a file through the normal client (token, school and branch included) and save it. */
export async function downloadFile(path: string, fallbackName: string): Promise<void> {
  const res = await api.get<Blob>(path, { responseType: 'blob' })
  const type = (res.headers['content-type'] as string | undefined)?.split(';')[0]?.trim() ?? res.data.type
  const disposition = res.headers['content-disposition'] as string | undefined
  const named = disposition?.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i)?.[1]
  saveBlob(res.data, named ? decodeURIComponent(named) : `${fallbackName}${EXT[type] ?? ''}`)
}

export function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

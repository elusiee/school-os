import { useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { useRefresh, useRun } from '@/features/shared/actions'
import { formatBytes } from '@/features/support/support-model'
import { getListAssetQueryKey, getUsageQueryKey, useUploadAsset } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import type { UploadAssetCategory } from '@/lib/api/generated/model'
import { CATEGORIES, type Category } from './files-model'

/** Add a file to the school's storage (POST /assets). */
export function UploadDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const upload = useUploadAsset(), run = useRun(), refresh = useRefresh()
  const input = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null), [category, setCategory] = useState<Category>('DOCUMENT'), [name, setName] = useState(''), [touched, setTouched] = useState(false)
  useEffect(() => { if (open) { setFile(null); setCategory('DOCUMENT'); setName(''); setTouched(false) } }, [open])

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setTouched(true)
    if (!file) return
    const ok = await run(async () => {
      await upload.mutateAsync({ data: { file }, params: { category: category as UploadAssetCategory, ...(name.trim() ? { name: name.trim() } : {}) } })
      await refresh(getListAssetQueryKey(), getUsageQueryKey())
    }, 'File uploaded.')
    if (ok) onOpenChange(false)
  }

  return (
    <Modal open={open} onOpenChange={(o) => !upload.isPending && onOpenChange(o)} size="md" title="Upload a file"
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={upload.isPending}>Cancel</Button><Button form="upload-form" type="submit" loading={upload.isPending}>Upload</Button></>}>
      <form id="upload-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="up-file" label="File" required error={touched && !file ? 'Choose a file to upload' : undefined}>
          {(a) => (
            <div className="flex flex-wrap items-center gap-3">
              <input ref={input} id={a.id} type="file" aria-label="Choose a file" className="sr-only" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
              <Button type="button" variant="secondary" onClick={() => input.current?.click()}>Choose a file</Button>
              <span className="min-w-0 truncate text-sm text-ink-2">{file ? `${file.name} (${formatBytes(file.size)})` : 'No file chosen'}</span>
            </div>
          )}
        </Field>
        <Field id="up-category" label="Category">{(a) => <Select {...a} value={category} onChange={(e) => setCategory(e.target.value as Category)}>{CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}</Select>}</Field>
        <Field id="up-name" label="Name (optional)" hint="Shown in the list. The file's own name is used when this is empty.">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
      </form>
    </Modal>
  )
}

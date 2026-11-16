import { content } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import { saveBlob } from '@/lib/download'
import type { AssetResponse } from '@/lib/api/generated/model'
import { assetTitle } from './files-model'

/** GET /assets/{id}/content, saved under the file's own name. The file comes back as bytes, so it is asked for as a blob (the generated type says string). */
export async function downloadAsset(a: Pick<AssetResponse, 'id' | 'name' | 'fileName'>): Promise<void> {
  if (!a.id) return
  const blob = (await content(a.id, undefined, { responseType: 'blob' })) as unknown as Blob
  saveBlob(blob, a.fileName || assetTitle(a))
}

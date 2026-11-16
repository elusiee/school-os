import { defineConfig } from 'orval'

export default defineConfig({
  admin: {
    input: { target: './derived-admin.json' },
    output: {
      mode: 'tags-split',
      target: '../src/lib/api/generated/endpoints',
      schemas: '../src/lib/api/generated/model',
      client: 'react-query',
      httpClient: 'axios',
      clean: true,
      override: {
        mutator: { path: '../src/lib/api/mutator.ts', name: 'adminApiRequest' },
      },
    },
  },
})


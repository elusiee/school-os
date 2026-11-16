import { defineConfig } from 'orval'

export default defineConfig({
  aula: {
    input: { target: './openapi/derived.json' },
    output: {
      mode: 'tags-split',
      target: './src/lib/api/generated/endpoints',
      schemas: './src/lib/api/generated/model',
      client: 'react-query',
      httpClient: 'axios',
      clean: true,
      override: {
        mutator: { path: './src/lib/api/mutator.ts', name: 'apiRequest' },
      },
    },
  },
})

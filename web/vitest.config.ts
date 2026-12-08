import { defineConfig } from 'vitest/config'
import path from 'node:path'

export default defineConfig({
  server: {
    fs: {
      allow: [path.resolve(__dirname, '..')]
    }
  },
  test: {
    environment: 'node',
    include: ['../Teste/web/**/*.test.ts']
  },
  resolve: {
    alias: {
      '@web': path.resolve(__dirname, 'src')
    }
  }
})

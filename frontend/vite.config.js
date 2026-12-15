import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  build: {
    // ExamMateAdventure (Three.js) is lazy-loaded in its own ~555 kB chunk (~139 kB gzip);
    // the main application chunk remains ~432 kB.
    chunkSizeWarningLimit: 600,
  },
})

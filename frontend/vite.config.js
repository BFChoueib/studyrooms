import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],
  // Read VITE_* variables from the project-root .env (same file as the backend).
  envDir: '..',
  // sockjs-client is a browser library that still references Node's `global`.
  define: { global: 'globalThis' },
  server: {
    port: 3000,
    strictPort: true
  }
});

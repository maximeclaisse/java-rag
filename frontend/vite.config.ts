import { devtools } from '@tanstack/devtools-vite'
import { tanstackStart } from '@tanstack/react-start/plugin/vite'
import viteReact from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The browser only ever talks to /api/** on its own origin. Here (development) and in nginx
// (Docker), that path is proxied to the Spring Boot backend.
const backendUrl = process.env.BACKEND_URL ?? 'http://localhost:8080'

const config = defineConfig({
  resolve: { tsconfigPaths: true },
  server: {
    proxy: {
      '/api': { target: backendUrl, changeOrigin: true },
    },
  },
  plugins: [
    // SPA mode: the production build is static files (a shell + assets), no Node server.
    tanstackStart({ spa: { enabled: true } }),
    devtools(),
    viteReact(),
  ],
})

export default config

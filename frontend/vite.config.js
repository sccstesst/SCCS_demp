import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { resolve } from 'node:path'
export default defineConfig({
  plugins: [react()],
  server: { host: '0.0.0.0', port: 5173, strictPort: true,
    proxy: { '/api': 'http://127.0.0.1:8080' } },
  build: { rollupOptions: { input: {
    main: resolve(process.cwd(), 'index.html'),
    cabinetDemo: resolve(process.cwd(), 'cabinet-demo.html'),
    cabinet: resolve(process.cwd(), 'cabinet.html'),
    adminCabinets: resolve(process.cwd(), 'admin-cabinets.html'),
    adminMqtt: resolve(process.cwd(), 'admin-mqtt.html')
  } } }
})

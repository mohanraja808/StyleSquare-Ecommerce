import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const backend = process.env.STYLESQUARE_API || 'http://127.0.0.1:8081';
export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    proxy: Object.fromEntries(['/api', '/actuator', '/swagger-ui', '/v3/api-docs'].map(path => [path, backend]))
  }
});


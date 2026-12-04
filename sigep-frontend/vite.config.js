import { defineConfig } from 'vite';
export default defineConfig({server:{host:'127.0.0.1',proxy:{'/api':process.env.SIGEP_API_TESTE==='1'?'http://127.0.0.1:18080':'http://127.0.0.1:8080'}}});

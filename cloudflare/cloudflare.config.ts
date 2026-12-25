import { defineConfig } from 'cloudflare/config';

export default defineConfig({
  name: 'neltech-electric-pole-survey',
  main: './worker.js',
  compatibility_date: '2026-12-01',
  assets: {
    directory: '../web',
    binding: 'ASSETS',
    run_worker_first: ['/api/*']
  }
});

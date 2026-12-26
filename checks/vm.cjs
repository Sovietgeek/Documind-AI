// Resolve the deployment exactly as Compose will, without needing a VM or any real secrets.
const { execFileSync } = require('node:child_process');
const assert = require('node:assert/strict');
const options = ['compose', '-p', 'documind-check',
  '-f', 'compose.demo.yaml', '-f', 'compose.staging.yaml', '-f', 'compose.vm.yaml',
  'config', '--format', 'json'];
const env = { ...process.env, REVIEW_HOST: 'review.example.invalid',
  REVIEW_HASH: 'test-placeholder', DEMO_DB_PASSWORD: 'test-placeholder' };
const { services } = JSON.parse(execFileSync('docker', options, { env, encoding: 'utf8' }));
for (const [name, service] of Object.entries(services)) {
  if (name !== 'gateway') assert.equal(service.ports?.length ?? 0, 0, name + ' must be private');
}
assert.deepEqual(services.gateway.ports.map(port => Number(port.published)).sort((a,b) => a-b), [80,443]);
const app = services.app;
assert.equal(app.build.dockerfile, 'Dockerfile.cloud');
assert.equal(app.environment.SPRING_PROFILES_ACTIVE, 'cloud,ollama');
assert.equal(app.environment.OLLAMA_BASE_URL, 'http://ollama:11434');
assert.equal(app.environment.OPENAI_API_KEY, '');
assert.equal(app.read_only, true);
for (const [name, target] of Object.entries({
  mysql: '/var/lib/mysql', qdrant: '/qdrant/storage', app: '/app/uploads',
  ollama: '/root/.ollama', gateway: '/data'
})) {
  assert.ok(services[name].volumes.some(v => v.type === 'volume' && v.source && v.target === target), name);
}
console.log('Verified VM ports, profiles and persistent volumes.');

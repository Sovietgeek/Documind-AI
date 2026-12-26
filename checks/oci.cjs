// Offline sizing only. Confirm actual home-region usage in OCI before launch.
const { execFileSync } = require('node:child_process');
const { readFileSync } = require('node:fs');
const assert = require('node:assert/strict');

const hours = 31 * 24;
const plan = { ocpus: 2, memoryGB: 12, bootGB: 50 };
const usage = [plan.ocpus * hours, plan.memoryGB * hours, plan.bootGB];
const limits = [1500, 9000, 200];
const labels = ['A1 OCPU-hours', 'A1 GB-hours', 'boot and block GB'];
for (const [index, amount] of usage.entries()) {
  assert.ok(amount <= limits[index], labels[index]);
  console.log(labels[index], amount, 'of', limits[index], 'assuming an unused allowance');
}

const images = ['compose.demo.yaml', 'compose.vm.yaml', 'Dockerfile'].flatMap(file =>
  [...readFileSync(file, 'utf8').matchAll(/^\s*(?:image:|FROM)\s+(\S+)/gm)].map(m => m[1]));
assert.equal(images.length, 5);
for (const image of images) {
  const manifest = JSON.parse(execFileSync('docker', ['buildx', 'imagetools', 'inspect', '--raw', image],
    { encoding: 'utf8', timeout: 45000 }));
  assert.ok(manifest.manifests?.some(({ platform }) =>
    platform?.os === 'linux' && platform.architecture === 'arm64'), image + ' needs linux/arm64');
  console.log('linux/arm64', image);
}

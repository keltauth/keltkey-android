// Tests of the signing action (sign-javascript-action M8, T10): the pure functions, and run() and both entry files
// with stub tools and a stub fetch. Run with: node --test .github/actions/sign/sign.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { X509Certificate } from 'node:crypto';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync, symlinkSync,
  writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  childEnv, cnCell, codeCell, command, decodeBase64, developerRow, escapeData, isAppId, isBlank, listLines, pemBlocks,
  releaseRow, renderSummary, run, secretsDecision,
} from './sign.mjs';

const MODULE = fileURLToPath(new URL('./sign.mjs', import.meta.url));
const POST = fileURLToPath(new URL('./post.mjs', import.meta.url));

// Public certificates of throwaway EC keys, made with keytool -genkeypair and keytool -exportcert -rfc; the keys were
// deleted. A: CN=x.y.dev, O=Test (the dev keystore of the flow tests); B: CN=other.dev; C: O=No CN; D: CN=one, CN=two.
const CERT_A = `-----BEGIN CERTIFICATE-----
MIIBWzCCAQKgAwIBAgIJALQcBkPM5a/uMAoGCCqGSM49BAMDMCExDTALBgNVBAoT
BFRlc3QxEDAOBgNVBAMTB3gueS5kZXYwIBcNMjYxMjA0MDkwNzQ4WhgPMjEyNjEx
MTAwOTA3NDhaMCExDTALBgNVBAoTBFRlc3QxEDAOBgNVBAMTB3gueS5kZXYwWTAT
BgcqhkjOPQIBBggqhkjOPQMBBwNCAASGak54vj5hlu25Zt0P+tVSFjYxVz6Cd7VY
fbOZViY+5O6E6NgPobC8GlQ3lg2HdqcRe/ZsM7yQlvmZJAUNMDfToyEwHzAdBgNV
HQ4EFgQUHqGE1f5hHUVcBjdix4xuvP5MWuwwCgYIKoZIzj0EAwMDRwAwRAIgYiWn
yiDJQ1tJSulJfz/jZhHUQUBhPsMCG3JeHocUdfACIGz0sTTCZQ5HIDDJ8WGGs5rh
o7o+PCtuxw+csif9wJR1
-----END CERTIFICATE-----`;
const CERT_B = `-----BEGIN CERTIFICATE-----
MIIBPzCB56ADAgECAgheaD3M0+1tXDAKBggqhkjOPQQDAzAUMRIwEAYDVQQDEwlv
dGhlci5kZXYwIBcNMjYxMjA0MDkwNzQ4WhgPMjEyNjExMTAwOTA3NDhaMBQxEjAQ
BgNVBAMTCW90aGVyLmRldjBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABCETxD9V
cgvJ2sttR8zJA4G8Br/UR6Gb+o8uQ5UNggbwPaJBiwauGS27whcxNCVXZQUfql1n
LaD0yuiPES1lkq6jITAfMB0GA1UdDgQWBBRPellzxFO95OKy4jW8wzna/QkExjAK
BggqhkjOPQQDAwNHADBEAiAYmYH2QZ0NiIrkzSGyKNi+O48L5EDgjWaWvqqYKnOM
HQIgd2iPie5K3JN+MkncESOmFcJNkX3CngVvHIVSwk9JMEw=
-----END CERTIFICATE-----`;
const CERT_C = `-----BEGIN CERTIFICATE-----
MIIBOTCB4KADAgECAgkA3Qbh0BIp/nEwCgYIKoZIzj0EAwMwEDEOMAwGA1UEChMF
Tm8gQ04wIBcNMjYxMjA0MDkwNzQ5WhgPMjEyNjExMTAwOTA3NDlaMBAxDjAMBgNV
BAoTBU5vIENOMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE+lLxlArumbfPRA2X
SfFEP9fDH0SjhObDyE66z5RQHJOcWXM4lu66lrEKCk431eT9TYJWtVIMvDP5cnHC
DGK+2KMhMB8wHQYDVR0OBBYEFKis57YTyI5gmxuSBqhUxkQRGAPsMAoGCCqGSM49
BAMDA0gAMEUCIGf+L0zW7SywcYLIcV0xNCtT+w8fHhdvYSKXIqJbtu5yAiEA7+HJ
0LYqERA6KPh+tjTckCSoLh73Iv0NJZEPMGV3NGo=
-----END CERTIFICATE-----`;
const CERT_D = `-----BEGIN CERTIFICATE-----
MIIBUDCB96ADAgECAggSFWvq/5eq/TAKBggqhkjOPQQDAzAcMQwwCgYDVQQDEwN0
d28xDDAKBgNVBAMTA29uZTAgFw0yNjEyMDQwOTA3NTBaGA8yMTI2MTExMDA5MDc1
MFowHDEMMAoGA1UEAxMDdHdvMQwwCgYDVQQDEwNvbmUwWTATBgcqhkjOPQIBBggq
hkjOPQMBBwNCAAQp0n0dLGPpv/80RZsVrJKTV0QzX5kZfH8hgux7S6++bty66+dc
cwUoX2ixJ8vtMTlSkXaavV49K1prhQ2v6GmioyEwHzAdBgNVHQ4EFgQU2iIbWglZ
wUMYGd05CgLhc/YUGRIwCgYIKoZIzj0EAwMDSAAwRQIgCpAE5jlwT+SnIXgFrzip
s8ckCP6SAmbM7ZMv3OQS3fMCIQCZJHr32WC+77OcmTWVR1duifQZIJ3NvL75TLmw
XnYG+Q==
-----END CERTIFICATE-----`;
// A's fingerprint as keytool -list -v printed it on its SHA256: line.
const FP = 'C7:02:6D:94:ED:96:E0:18:96:2D:E6:F7:60:FC:65:25:FE:D9:5C:C4:13:40:CC:5B:95:DC:0F:56:22:96:99:88';
const FP_B = new X509Certificate(CERT_B).fingerprint256;

const EMPTY_RELEASE = 'empty: release builds show the stub until the Play app signing fingerprints are added '
  + '(TECHNICAL.md, *Release procedure*)';
const ALL_SECRETS = 'KELTKEY_DEV_KEYSTORE_BASE64, KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_ALIAS, '
  + 'KELTKEY_DEV_KEY_PASSWORD';
const INPUT = 'x.y.dev-logging-unsigned.apk';
const OUTPUT = 'signed/x.y.dev-logging.apk';
const DEV_LIST = 'app/signing-certificates/x.y.dev/certificates.txt';
const RELEASE_LIST = 'app/signing-certificates/x.y/certificates.txt';

// ---- Pure functions ----

test('escapeData and command escape %, CR and LF', () => {
  assert.equal(escapeData('a%b\rc\nd'), 'a%25b%0Dc%0Ad');
  assert.equal(escapeData('%0A'), '%250A');
  assert.equal(command('error', 'x\ny'), '::error::x%0Ay\n');
  assert.equal(command('notice', 'n'), '::notice::n\n');
});

test('isBlank uses the whitespace of trim()', () => {
  for (const value of [undefined, '', ' \t\n\r\v\f', '\u00a0', '\u3000']) assert.equal(isBlank(value), true);
  for (const value of ['a', ' a ']) assert.equal(isBlank(value), false);
});

test('secretsDecision', () => {
  const all = { KELTKEY_DEV_KEYSTORE_BASE64: 'b', KELTKEY_DEV_KEYSTORE_PASSWORD: 'p', KELTKEY_DEV_KEY_ALIAS: 'a',
    KELTKEY_DEV_KEY_PASSWORD: 'k' };
  assert.deepEqual(secretsDecision(all, 'push'), { missing: [], skip: false, kind: null, message: null });
  const two = { ...all, KELTKEY_DEV_KEYSTORE_PASSWORD: '', KELTKEY_DEV_KEY_PASSWORD: undefined };
  assert.deepEqual(secretsDecision(two, 'pull_request'), {
    missing: ['KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_PASSWORD'], skip: true, kind: 'notice',
    message: 'This pull request run has no dev key (KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_PASSWORD); its APK '
      + 'stays unsigned.',
  });
  for (const event of ['push', 'workflow_dispatch']) {
    assert.deepEqual(secretsDecision(two, event), {
      missing: ['KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_PASSWORD'], skip: false, kind: 'error',
      message: 'Missing repository secrets: KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_PASSWORD. See FORKING.md.',
    });
  }
  const { KELTKEY_DEV_KEY_ALIAS, ...withoutAlias } = all;
  assert.deepEqual(secretsDecision({ ...withoutAlias, KELTKEY_DEV_KEYSTORE_BASE64: ' \n' }, 'push').missing,
    ['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEY_ALIAS']);
  assert.equal(KELTKEY_DEV_KEY_ALIAS, 'a');
});

test('isAppId', () => {
  for (const value of ['app.keltkey', 'a_b.c1']) assert.equal(isAppId(value), true, value);
  for (const value of ['app', '1a.b', 'a-b.c', 'a..b', 'a.b\n']) assert.equal(isAppId(value), false, value);
});

test('listLines', () => {
  assert.deepEqual(listLines('# comment\n\nA\n  B \t\nC\r\n  # x\n\u00a0D\u00a0\nlast'), ['A', 'B', 'C', 'D', 'last']);
  assert.deepEqual(listLines(''), []);
});

test('releaseRow and developerRow', () => {
  assert.equal(releaseRow(null), 'no folder');
  assert.equal(releaseRow('# only\n# comments\n'), EMPTY_RELEASE);
  assert.equal(releaseRow('A\n'), '1 fingerprints');
  assert.equal(releaseRow('A\n# c\nB'), '2 fingerprints');
  assert.deepEqual(developerRow('n', 'e'), { unset: [], cell: 'both set' });
  assert.deepEqual(developerRow('n', ' \t'), { unset: ['DEVELOPER_EMAIL'], cell: 'not set: DEVELOPER_EMAIL' });
  assert.deepEqual(developerRow(undefined, ''),
    { unset: ['DEVELOPER_NAME', 'DEVELOPER_EMAIL'], cell: 'not set: DEVELOPER_NAME, DEVELOPER_EMAIL' });
});

test('pemBlocks', () => {
  assert.deepEqual(pemBlocks('Signer #1 certificate DN: CN=a\n'), []);
  assert.deepEqual(pemBlocks(`V3.0 Signer: certificate DN: CN=x.y.dev, O=Test\n${CERT_A}\nWARNING: x\n`), [CERT_A]);
  assert.deepEqual(pemBlocks(`${CERT_B}\ntext\n${CERT_A}\n`), [CERT_B, CERT_A]);
});

test('the test certificates', () => {
  const a = new X509Certificate(CERT_A);
  assert.equal(a.fingerprint256, FP);
  assert.equal(a.toLegacyObject().subject.CN, 'x.y.dev');
  assert.equal('CN' in new X509Certificate(CERT_C).toLegacyObject().subject, false);
  const cns = new X509Certificate(CERT_D).toLegacyObject().subject.CN;
  assert.ok(Array.isArray(cns));
  assert.deepEqual([...cns].sort(), ['one', 'two']);
});

test('codeCell and cnCell', () => {
  assert.equal(codeCell('a'), '`a`');
  assert.equal(codeCell('a`b'), '`` a`b ``');
  assert.equal(codeCell('a``b'), '``` a``b ```');
  assert.equal(codeCell('a|b'), '`a\\|b`');
  assert.equal(cnCell(undefined), '— (the DN has no CN)');
  assert.equal(cnCell([]), '— (the DN has no CN)');
  assert.equal(cnCell('a'), '`a`');
  assert.equal(cnCell(['a', 'b|c']), '`a`, `b\\|c`');
});

test('renderSummary', () => {
  const row = { file: 'x.apk', cn: '`x`', fingerprint: FP, signedWith: 'dev keystore', onList: 'yes', devList: 'l.txt',
    release: 'no folder', developer: 'both set' };
  assert.equal(renderSummary(row), '### Signing certificate of x.apk\n| | |\n|---|---|\n| Certificate CN | `x` |\n'
    + `| SHA-256 (Play Console format) | \`${FP}\` |\n| Signed with | dev keystore |\n| On the list l.txt | yes |\n`
    + '| Release list | no folder |\n| Developer variables | both set |\n');
  const failed = { ...row, cn: '—', fingerprint: null, signedWith: '— (not signed: r)', onList: '—' };
  assert.equal(renderSummary(failed), '### Signing certificate of x.apk\n| | |\n|---|---|\n| Certificate CN | — |\n'
    + '| SHA-256 (Play Console format) | — |\n| Signed with | — (not signed: r) |\n| On the list l.txt | — |\n'
    + '| Release list | no folder |\n| Developer variables | both set |\n');
});

test('decodeBase64', () => {
  assert.equal(decodeBase64('aGVs\nbG8=\n').toString(), 'hello');
  assert.equal(decodeBase64('aGVsbG8h').toString(), 'hello!');
  for (const value of ['aGVs bG8=', 'aGVsbG8=\r', 'aGVsbG8', 'aGV-bG8=', 'YQ==YQ==']) {
    assert.equal(decodeBase64(value), null, value);
  }
});

test('childEnv', () => {
  const env = { INPUT_X: '1', ACTIONS_RUNTIME_TOKEN: '2', PATH: '/p', JAVA_HOME: '/j' };
  assert.deepEqual(childEnv(env, { E: 'e' }), { PATH: '/p', JAVA_HOME: '/j', E: 'e' });
  assert.deepEqual(childEnv(env), { PATH: '/p', JAVA_HOME: '/j' });
});

// ---- Flow tests ----

function collect() {
  const stdout = [];
  const stderr = [];
  return { stdout: (text) => stdout.push(text), stderr: (text) => stderr.push(text),
    stdoutText: () => stdout.join(''), stderrText: () => stderr.join('') };
}

// What apksigner verify --print-certs-pem prints: per signer its DN and digest lines and its PEM block.
const verifyOut = (...pems) => pems.map((pem) => {
  const certificate = new X509Certificate(pem);
  return `V3.0 Signer: certificate DN: ${certificate.subject.split('\n').reverse().join(', ')}\n`
    + `V3.0 Signer: certificate SHA-256 digest: ${certificate.fingerprint256.replaceAll(':', '').toLowerCase()}\n`
    + `${pem}\n`;
}).join('');

const stubHead = (ctl, name) => `#!/bin/sh
C='${ctl}'
printf '%s\\n' "${name} $*" >> "$C/args.log"
export -p > "$C/env.${name}-$1"
v() { read -r x < "$C/$1"; printf '%s' "$x"; }
`;

const STUBS = {
  aapt2: `if [ -f "$C/aapt2.stderr" ]; then /bin/cat "$C/aapt2.stderr" >&2; fi
s=$(v aapt2.status); if [ "$s" != 0 ]; then exit "$s"; fi
printf '%s\\nextra line\\n' "$(v package)"
`,
  zipalign: `printf 'Verifying alignment of %s\\n' "$6"
case "$6" in signed/*) s=$(v zipalign.out.status) ;; *) s=$(v zipalign.in.status) ;; esac
if [ "$s" != 0 ]; then printf 'misaligned %s\\n' "$6" >&2; exit "$s"; fi
`,
  apksigner: `case "$1" in
sign)
  if [ "$KELTKEY_DEV_KEYSTORE_PASSWORD" != storepw ] || [ "$KELTKEY_DEV_KEY_PASSWORD" != keypw ]; then
    echo 'wrong passwords' >&2; exit 9
  fi
  out=; prev=; last=
  for a in "$@"; do if [ "$prev" = --out ]; then out=$a; fi; prev=$a; last=$a; done
  s=$(v sign.status); if [ "$s" != 0 ]; then echo 'sign failed' >&2; exit "$s"; fi
  /bin/cp "$last" "$out" || exit 1
  echo 'sign stdout'
  ;;
verify)
  /bin/cat "$C/verify.out"
  echo 'verify stderr' >&2
  exit "$(v verify.status)"
  ;;
esac
`,
  keytool: `if [ "$KELTKEY_DEV_KEYSTORE_PASSWORD" != storepw ]; then exit 9; fi
prev=; ks=
for a in "$@"; do if [ "$prev" = -keystore ]; then ks=$a; fi; prev=$a; done
if [ ! -f "$ks" ]; then echo "no keystore $ks" >&2; exit 8; fi
/bin/cat "$C/keytool.out"
exit "$(v keytool.status)"
`,
};

function writeStub(file, ctl, name) {
  writeFileSync(file, stubHead(ctl, name) + STUBS[name], { mode: 0o755 });
}

const text = (body, status = 200) => () => new Response(body, { status });

// A temporary workspace, runner files, stub tools and a stub fetch. ctl overrides the stubs' behaviour files, env
// the environment (undefined removes a variable; a function gets the paths), lists the responses per list (null: 404).
function setup({ ctl = {}, env = {}, lists = {} } = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'sign-flow-'));
  const paths = { dir, ws: join(dir, 'ws'), temp: join(dir, 'temp'), bt: join(dir, 'bt'), kt: join(dir, 'kt'),
    ctl: join(dir, 'ctl'), output: join(dir, 'output'), summary: join(dir, 'summary'), state: join(dir, 'state') };
  for (const folder of [paths.ws, join(paths.ws, 'unsigned'), paths.temp, paths.bt, paths.kt, paths.ctl]) {
    mkdirSync(folder, { recursive: true });
  }
  writeFileSync(join(paths.ws, 'unsigned', INPUT), 'APK');
  for (const file of [paths.output, paths.summary, paths.state, join(paths.ctl, 'args.log')]) writeFileSync(file, '');
  const behaviour = {
    package: 'x.y.dev', 'aapt2.status': '0', 'zipalign.in.status': '0', 'zipalign.out.status': '0',
    'sign.status': '0', 'verify.status': '0', 'verify.out': verifyOut(CERT_A), 'keytool.status': '0',
    'keytool.out': CERT_A,
    ...ctl,
  };
  for (const [name, value] of Object.entries(behaviour)) {
    if (value !== undefined) writeFileSync(join(paths.ctl, name), `${value}\n`);
  }
  for (const name of ['aapt2', 'zipalign', 'apksigner']) writeStub(join(paths.bt, name), paths.ctl, name);
  writeStub(join(paths.kt, 'keytool'), paths.ctl, 'keytool');

  const fullEnv = {
    PATH: paths.kt, GITHUB_WORKSPACE: paths.ws, GITHUB_OUTPUT: paths.output, GITHUB_STEP_SUMMARY: paths.summary,
    GITHUB_STATE: paths.state, RUNNER_TEMP: paths.temp, GITHUB_API_URL: 'https://api.github.test',
    GITHUB_REPOSITORY: 'o/r', GITHUB_SHA: 'abc123', GITHUB_EVENT_NAME: 'push', ACTIONS_RUNTIME_TOKEN: 'runtime',
    INPUT_VARIANT: 'logging', INPUT_BUILD_TOOLS: paths.bt, INPUT_APPLICATION_ID: 'x.y', INPUT_DEVELOPER_NAME: 'Dev',
    INPUT_DEVELOPER_EMAIL: 'dev@example.org', INPUT_TOKEN: 'run-token',
    INPUT_KELTKEY_DEV_KEYSTORE_BASE64: Buffer.from('keystore bytes').toString('base64'),
    INPUT_KELTKEY_DEV_KEYSTORE_PASSWORD: 'storepw', INPUT_KELTKEY_DEV_KEY_ALIAS: 'devkey',
    INPUT_KELTKEY_DEV_KEY_PASSWORD: 'keypw',
    ...(typeof env === 'function' ? env(paths) : env),
  };
  for (const key of Object.keys(fullEnv)) if (fullEnv[key] === undefined) delete fullEnv[key];

  const responses = { [DEV_LIST]: text(`# dev list\n${FP}\n`), [RELEASE_LIST]: text('# Play app signing\n'), ...lists };
  const requests = [];
  const returned = [];
  const fetch = async (url, init) => {
    requests.push({ url, init });
    const path = new URL(url).pathname.replace(/^\/repos\/o\/r\/contents\//, '');
    const response = responses[path];
    const result = response ? response() : new Response(JSON.stringify({ message: 'Not Found' }), { status: 404 });
    returned.push(result);
    return result;
  };
  return { paths, env: fullEnv, fetch, requests, returned };
}

async function go(options) {
  const context = setup(options);
  options?.before?.(context.paths);
  const out = collect();
  const code = await run({ env: context.env, fetch: context.fetch, out });
  const read = (file) => (existsSync(file) ? readFileSync(file, 'utf8') : null);
  return { ...context, code, stdout: out.stdoutText(), stderr: out.stderrText(), summary: read(context.paths.summary),
    output: read(context.paths.output), args: read(join(context.paths.ctl, 'args.log')),
    toolEnv: (name) => read(join(context.paths.ctl, `env.${name}`)),
    signed: existsSync(join(context.paths.ws, 'signed')), apk: existsSync(join(context.paths.ws, OUTPUT)) };
}

function summary({ cn = '`x.y.dev`', fingerprint = FP, signedWith = 'dev keystore', onList = 'yes',
  release = EMPTY_RELEASE, developer = 'both set' } = {}) {
  return renderSummary({ file: 'x.y.dev-logging.apk', cn, fingerprint, signedWith, onList, devList: DEV_LIST, release,
    developer });
}

const notSigned = (reason) => `— (not signed: ${reason})`;
const FP_LINE = `Signing certificate SHA-256 (Play Console format): ${FP}\n`;

test('run signs and checks', async () => {
  const r = await go();
  assert.equal(r.code, 0);
  assert.equal(r.stdout, `Read ${DEV_LIST} at abc123.\nRead ${RELEASE_LIST} at abc123.\nDev keystore decoded.\n`
    + 'sign stdout\n::notice::The release list is empty; release builds show the stub.\n'
    + `Signed ${OUTPUT}.\n${FP_LINE}`);
  assert.equal(r.summary, summary());
  assert.equal(r.output, 'signed=true\n');
  assert.equal(r.apk, true);
  const keystore = join(r.paths.temp, 'keltkey-dev.jks');
  assert.equal(readFileSync(keystore, 'utf8'), 'keystore bytes');
  assert.equal(statSync(keystore).mode & 0o777, 0o600);
  assert.equal(r.requests.length, 2);
  for (const { url, init } of r.requests) {
    assert.match(url, /^https:\/\/api\.github\.test\/repos\/o\/r\/contents\/app\/signing-certificates\/.+\?ref=abc123$/);
    assert.equal(init.headers.Authorization, 'Bearer run-token');
    assert.equal(init.headers.Accept, 'application/vnd.github.raw+json');
  }
  assert.doesNotMatch(r.args, /storepw|keypw/);
  assert.match(r.args, /^keytool -exportcert -rfc -keystore .*keltkey-dev\.jks -alias devkey -storepass:env /m);
  assert.match(r.args, /^apksigner sign --ks .*keltkey-dev\.jks --ks-key-alias devkey --ks-pass /m);
  assert.match(r.args, /^apksigner verify --print-certs-pem signed\/x\.y\.dev-logging\.apk$/m);
  assert.doesNotMatch(r.stdout, /BEGIN CERTIFICATE/);
  for (const name of ['aapt2-dump', 'zipalign--c', 'apksigner-verify']) {
    assert.doesNotMatch(r.toolEnv(name), /KELTKEY_DEV_|INPUT_|ACTIONS_/, name);
  }
  for (const name of ['keytool--exportcert', 'apksigner-sign']) {
    assert.doesNotMatch(r.toolEnv(name), /INPUT_|ACTIONS_|KELTKEY_DEV_KEYSTORE_BASE64|KELTKEY_DEV_KEY_ALIAS/, name);
  }
  assert.doesNotMatch(r.toolEnv('keytool--exportcert'), /KELTKEY_DEV_KEY_PASSWORD/);
});

const noSecrets = Object.fromEntries(['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEYSTORE_PASSWORD',
  'KELTKEY_DEV_KEY_ALIAS', 'KELTKEY_DEV_KEY_PASSWORD'].map((name) => [`INPUT_${name}`, '']));

test('run skips signing on a pull request without secrets', async () => {
  const r = await go({ env: { ...noSecrets, GITHUB_EVENT_NAME: 'pull_request' } });
  assert.equal(r.code, 0);
  assert.equal(r.stdout, `::notice::This pull request run has no dev key (${ALL_SECRETS}); its APK stays unsigned.\n`);
  assert.equal(r.output, 'signed=false\n');
  assert.equal(r.summary, '');
  assert.equal(r.args, '');
  assert.equal(r.requests.length, 0);
});

test('run fails on a push without secrets', async () => {
  const r = await go({ env: noSecrets });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, `::error::Missing repository secrets: ${ALL_SECRETS}. See FORKING.md.\n`);
  assert.equal(r.output, '');
});

test('run fails on an invalid APPLICATION_ID', async () => {
  const r = await go({ env: { INPUT_APPLICATION_ID: 'x' } });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '::error::APPLICATION_ID is not an app id.\n');
  assert.equal(r.args, '');
  assert.equal(r.requests.length, 0);
});

test('run reports a missing release folder', async () => {
  const r = await go({ lists: { [RELEASE_LIST]: () => new Response('{"message":"Not Found"}', { status: 404 }) } });
  assert.equal(r.code, 0);
  assert.match(r.stdout, /^Read app\/signing-certificates\/x\.y\.dev\/certificates\.txt at abc123\.\nNo folder app\/signing-certificates\/x\.y at abc123\.\n/);
  assert.doesNotMatch(r.stdout, /::notice::/);
  assert.equal(r.summary, summary({ release: 'no folder' }));
});

for (const [name, lists, message] of [
  ['the dev list 404', { [DEV_LIST]: () => new Response('{"message":"Not Found"}', { status: 404 }) },
    `Could not read ${DEV_LIST} at abc123: HTTP 404`],
  ['fetch throwing', { [DEV_LIST]: () => { throw new TypeError('fetch failed', { cause: new Error('ENOTFOUND') }); } },
    `Could not read ${DEV_LIST} at abc123: fetch failed (ENOTFOUND)`],
  ['a 500 with a JSON body', { [RELEASE_LIST]: text('{"message":"Server Error"}', 500) },
    `Could not read ${RELEASE_LIST} at abc123: HTTP 500`],
  ['a body that cannot be read', { [DEV_LIST]: () => ({ status: 200, arrayBuffer: () => Promise.reject(new Error('reset')) }) },
    `Could not read ${DEV_LIST} at abc123: reset`],
]) {
  test(`run fails on ${name}`, async () => {
    const r = await go({ lists });
    assert.equal(r.code, 1);
    assert.equal(r.stdout.split('\n').at(-2), `::error::${message}`);
    assert.equal(r.summary, '');
    assert.equal(r.args, '');
    for (const response of r.returned) {
      if (response.status !== 200) assert.equal(response.bodyUsed, false);
    }
  });
}

test('run fails on invalid Base64', async () => {
  const r = await go({ env: { INPUT_KELTKEY_DEV_KEYSTORE_BASE64: 'not base64!' } });
  assert.equal(r.code, 1);
  assert.equal(r.stdout.split('\n').at(-2), '::error::KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64.');
  assert.equal(existsSync(join(r.paths.temp, 'keltkey-dev.jks')), false);
  assert.equal(r.summary, '');
});

test('run fails when the keystore file already exists', async () => {
  const r = await go({ before: (paths) => writeFileSync(join(paths.temp, 'keltkey-dev.jks'), 'old') });
  assert.equal(r.code, 1);
  assert.match(r.stdout.split('\n').at(-2), /^::error::The sign action failed: EEXIST: /);
  assert.equal(readFileSync(join(r.paths.temp, 'keltkey-dev.jks'), 'utf8'), 'old');
  assert.equal(r.summary, '');
  assert.equal(r.args, '');
});

// Failures of the sign phase: the annotation, then the summary, then the fingerprint line when it is known.
async function failing(options, { message, unexpected = false, fingerprint = true, signedWith, ...row }) {
  const r = await go(options);
  assert.equal(r.code, 1);
  if (typeof message === 'function') message = message(r.paths);
  const annotation = `::error::${message}\n`;
  assert.ok(r.stdout.includes(annotation), r.stdout);
  assert.ok(r.stdout.endsWith(annotation + (fingerprint ? FP_LINE : '')), r.stdout);
  assert.equal(r.summary, summary({ fingerprint: fingerprint ? FP : null, cn: '—', onList: fingerprint ? 'yes' : '—',
    signedWith: signedWith ?? notSigned(unexpected ? 'the job failed' : message), ...row }));
  assert.equal(r.signed, false);
  assert.equal(r.output, '');
  return r;
}

for (const [name, file] of [['two files', 'b.apk'], ['a dot-file', '.hidden']]) {
  test(`run fails when the artifact holds ${name}`, async () => {
    const r = await failing({ before: (paths) => writeFileSync(join(paths.ws, 'unsigned', file), '') },
      { message: `The artifact does not hold exactly ${INPUT}.`, fingerprint: false });
    assert.equal(r.args, '');
  });
}

test('run fails on a package mismatch', async () => {
  await failing({ ctl: { package: 'other' } },
    { message: `${INPUT}'s package is other, not x.y.dev.`, fingerprint: false });
});

// insecure-build T13, T16: VARIANT insecure signs ‹APPLICATION_ID›.dev.insecure-logging-unsigned.apk, whose package is
// ‹APPLICATION_ID›.dev.insecure, and checks the signer against the dev build's list.
const INSECURE_INPUT = 'x.y.dev.insecure-logging-unsigned.apk';
const INSECURE_OUTPUT = 'signed/x.y.dev.insecure-logging.apk';
const insecure = (more = {}) => ({
  ...more,
  ctl: { package: 'x.y.dev.insecure', ...more.ctl },
  env: { INPUT_VARIANT: 'insecure', ...more.env },
  before: (paths) => {
    rmSync(join(paths.ws, 'unsigned', INPUT));
    writeFileSync(join(paths.ws, 'unsigned', INSECURE_INPUT), 'APK');
  },
});

test('run signs the insecure build and checks it against the dev list', async () => {
  const r = await go(insecure());
  assert.equal(r.code, 0, r.stdout);
  assert.ok(r.stdout.startsWith(`Read ${DEV_LIST} at abc123.\nRead ${RELEASE_LIST} at abc123.\n`), r.stdout);
  assert.ok(r.stdout.includes(`Signed ${INSECURE_OUTPUT}.\n`), r.stdout);
  assert.equal(existsSync(join(r.paths.ws, INSECURE_OUTPUT)), true);
  assert.equal(r.output, 'signed=true\n');
  assert.ok(r.summary.includes('x.y.dev.insecure-logging.apk'), r.summary);
  assert.ok(r.summary.includes(DEV_LIST), r.summary);
  assert.ok(!r.requests.some(({ url }) => url.includes('x.y.dev.insecure')), 'no list is read for the insecure app id');
});

test('run fails when the insecure build has the dev build\'s package', async () => {
  const r = await go(insecure({ ctl: { package: 'x.y.dev' } }));
  assert.equal(r.code, 1);
  assert.ok(r.stdout.includes(`::error::${INSECURE_INPUT}'s package is x.y.dev, not x.y.dev.insecure.\n`), r.stdout);
  assert.equal(r.signed, false);
});

test('run fails when the insecure variant gets the dev build\'s APK', async () => {
  const r = await go({ env: { INPUT_VARIANT: 'insecure' } });
  assert.equal(r.code, 1);
  assert.ok(r.stdout.includes(`::error::The artifact does not hold exactly ${INSECURE_INPUT}.\n`), r.stdout);
});

test('run fails when aapt2 fails', async () => {
  const r = await failing({ ctl: { 'aapt2.status': '1', 'aapt2.stderr': 'bad apk' } },
    { message: `aapt2 could not read unsigned/${INPUT}.`, unexpected: true, fingerprint: false });
  assert.ok(r.stdout.includes(`bad apk\n::error::aapt2 could not read unsigned/${INPUT}.\n`));
});

test('run fails on a key that is not on the dev list', async () => {
  const message = `x.y.dev would be signed with ${FP}, which is not on ${DEV_LIST}; add the fingerprint there (with `
    + 'its proof) or use the right key.';
  const r = await failing({ lists: { [DEV_LIST]: text(`${FP_B}\n`) } }, { message, onList: 'no' });
  assert.doesNotMatch(r.args, /apksigner|zipalign/);
});

test('run finds a fingerprint padded with a non-breaking space on the dev list', async () => {
  const r = await go({ lists: { [DEV_LIST]: text(`\u00a0${FP}\u00a0\n`) } });
  assert.equal(r.code, 0);
  assert.equal(r.summary, summary());
});

test('run fails when keytool fails or prints no certificate', async () => {
  await failing({ ctl: { 'keytool.status': '1' } },
    { message: 'keytool could not read the dev keystore.', fingerprint: false });
  const r = await failing({ ctl: { 'keytool.out': 'Warning: no certificate' } },
    { message: 'keytool printed no certificate for the dev keystore.', fingerprint: false });
  assert.doesNotMatch(r.stdout, /Warning|Signing certificate SHA-256/);
});

test('run fails on a misaligned input', async () => {
  const r = await failing({ ctl: { 'zipalign.in.status': '1' } },
    { message: `${INPUT} is not aligned for 16 KB pages (zipalign -c -P 16 -v 4).`, onList: 'yes' });
  assert.ok(r.stdout.includes(`misaligned unsigned/${INPUT}\n`));
  assert.doesNotMatch(r.stdout, /Verifying alignment/);
  assert.doesNotMatch(r.args, /apksigner/);
});

test('run fails when apksigner sign fails', async () => {
  const r = await failing({ ctl: { 'sign.status': '2' } },
    { message: `apksigner could not sign ${INPUT}.`, onList: 'yes' });
  assert.ok(r.stdout.includes('sign failed\n'));
});

test('run fails when apksigner verify fails, and prints its output', async () => {
  const r = await failing({ ctl: { 'verify.status': '1' } },
    { message: `apksigner could not verify ${OUTPUT}.`, onList: 'yes', signedWith: 'dev keystore' });
  assert.ok(r.stdout.includes('V3.0 Signer: certificate DN: CN=x.y.dev, O=Test\n'));
  assert.ok(r.stdout.includes(`${CERT_A}\n`));
  assert.ok(r.stdout.includes('\nverify stderr\n'));
});

for (const [name, pems, message] of [
  ['two signers', [CERT_A, CERT_B], `${OUTPUT} has 2 signing certificates; expected one.`],
  ['no signer', [], `${OUTPUT} has 0 signing certificates; expected one.`],
  ['a different signer', [CERT_B], `${OUTPUT} is not signed with the dev keystore's certificate.`],
]) {
  test(`run fails on ${name}`, async () => {
    await failing({ ctl: { 'verify.out': verifyOut(...pems) } },
      { message, onList: 'yes', signedWith: 'dev keystore' });
  });
}

test('run counts a signer printed twice once', async () => {
  const r = await go({ ctl: { 'verify.out': verifyOut(CERT_A, CERT_A) } });
  assert.equal(r.code, 0, r.stdout);
  assert.equal(r.summary, summary());
});

test('run fails on a misaligned output', async () => {
  await failing({ ctl: { 'zipalign.out.status': '1' } }, { message: `${OUTPUT} is not aligned for 16 KB pages `
    + '(zipalign -c -P 16 -v 4).', onList: 'yes', signedWith: 'dev keystore', cn: '`x.y.dev`' });
});

for (const [name, pem, cn] of [
  ['a DN without CN', CERT_C, () => '— (the DN has no CN)'],
  ['a DN with two CNs', CERT_D, (row) => {
    assert.match(row, /`one`/);
    assert.match(row, /`two`/);
    return cnCell(new X509Certificate(CERT_D).toLegacyObject().subject.CN);
  }],
]) {
  test(`run signs ${name}`, async () => {
    const fingerprint = new X509Certificate(pem).fingerprint256;
    const r = await go({ ctl: { 'keytool.out': pem, 'verify.out': verifyOut(pem) },
      lists: { [DEV_LIST]: text(`${fingerprint}\n`) } });
    assert.equal(r.code, 0, r.stdout);
    const row = r.summary.split('\n')[3];
    assert.equal(r.summary, summary({ fingerprint, cn: cn(row) }));
  });
}

test('run reports a broken certificate from apksigner verify before the summary', async () => {
  const r = await go({ ctl: { 'verify.out': '-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----' } });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /\n::error::The sign action failed: [^\n]+\nSigning certificate SHA-256 [^\n]+\n$/);
  assert.ok(r.stdout.endsWith(FP_LINE));
  assert.ok(r.stderr.length > 0);
  assert.equal(r.summary, summary({ cn: '—', signedWith: 'dev keystore' }));
  assert.equal(r.signed, false);
  assert.equal(r.output, '');
});

test('run warns about a blank developer variable', async () => {
  const r = await go({ env: { INPUT_DEVELOPER_EMAIL: ' ' } });
  assert.equal(r.code, 0);
  assert.ok(r.stdout.includes('::warning::The APK is signed with the dev keystore, but DEVELOPER_EMAIL is not set; its '
    + 'privacy policy names no developer.\n::notice::'));
  assert.equal(r.summary, summary({ developer: 'not set: DEVELOPER_EMAIL' }));
});

test('run gives no notice for a release list with two fingerprints', async () => {
  const r = await go({ lists: { [RELEASE_LIST]: text(`# Play\n${FP}\n${FP_B}\n`) } });
  assert.equal(r.code, 0);
  assert.doesNotMatch(r.stdout, /::notice::/);
  assert.equal(r.summary, summary({ release: '2 fingerprints' }));
});

test('run reports an exception of the sign phase before the summary', async () => {
  const r = await go({ before: (paths) => writeFileSync(join(paths.ws, 'signed'), '') });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /::error::The sign action failed: .+\n/);
  assert.ok(r.stdout.endsWith(FP_LINE));
  assert.ok(r.stderr.length > 0);
  assert.equal(r.summary, summary({ cn: '—', signedWith: notSigned('the job failed') }));
  assert.equal(r.output, '');
});

// A tool that cannot be started fails at its first call (M11), after both lists are read and the keystore is written.
async function missingTool(options, message, fingerprint) {
  const r = await failing(options, { message, unexpected: true, fingerprint });
  assert.equal(r.requests.length, 2);
  assert.equal(existsSync(join(r.paths.temp, 'keltkey-dev.jks')), true);
  assert.equal(r.stderr, '');
  assert.doesNotMatch(r.stdout, /The sign action failed/);
  return r;
}

test('run fails on a missing aapt2', async () => {
  const r = await missingTool({ before: (paths) => rmSync(join(paths.bt, 'aapt2')) },
    (paths) => `${paths.bt}/aapt2 is missing on this runner image.`, false);
  assert.equal(r.args, '');
});

test('run fails when keytool is not on PATH, also with one in JAVA_HOME/bin', async () => {
  const empty = mkdtempSync(join(tmpdir(), 'sign-empty-'));
  const r = await missingTool({ env: (paths) => ({ PATH: empty, JAVA_HOME: join(paths.dir, 'jdk') }),
    before: (paths) => {
      mkdirSync(join(paths.dir, 'jdk', 'bin'), { recursive: true });
      writeStub(join(paths.dir, 'jdk', 'bin', 'keytool'), paths.ctl, 'keytool');
    } }, 'keytool is missing on this runner image (not on PATH).', false);
  assert.equal(r.args, `aapt2 dump packagename unsigned/${INPUT}\n`);
});

test('run uses keytool through a symlink on PATH', async () => {
  const r = await go({ env: (paths) => ({ PATH: join(paths.dir, 'link') }), before: (paths) => {
    mkdirSync(join(paths.dir, 'link'));
    symlinkSync(join(paths.kt, 'keytool'), join(paths.dir, 'link', 'keytool'));
  } });
  assert.equal(r.code, 0, r.stdout);
  assert.match(r.args, /^keytool -exportcert -rfc -keystore /m);
});

test('run fails on a zipalign that is not executable', async () => {
  const r = await missingTool({ before: (paths) => chmodSync(join(paths.bt, 'zipalign'), 0o644) },
    (paths) => `${paths.bt}/zipalign is missing on this runner image.`, true);
  assert.doesNotMatch(r.args, /^(zipalign|apksigner) /m);
  assert.doesNotMatch(r.stdout, /not aligned/);
});

test('run fails on a missing apksigner', async () => {
  const r = await missingTool({ before: (paths) => rmSync(join(paths.bt, 'apksigner')) },
    (paths) => `${paths.bt}/apksigner is missing on this runner image.`, true);
  assert.match(r.args, /^zipalign -c -P 16 -v 4 unsigned\//m);
  assert.doesNotMatch(r.args, /^apksigner /m);
});

// ---- Entry files ----

function start(file, env) {
  const result = spawnSync(process.execPath, [file], { env, encoding: 'utf8' });
  return { code: result.status, stdout: result.stdout };
}

const REMOVED = 'Dev keystore removed, if there was one.\n';

test('post.mjs only removes the keystore', () => {
  const { paths, env } = setup();
  const keystore = join(paths.temp, 'keltkey-dev.jks');
  writeFileSync(keystore, 'k');
  let r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  assert.equal(existsSync(keystore), false);
  for (const file of [join(paths.ctl, 'args.log'), paths.output, paths.summary, paths.state]) {
    assert.equal(readFileSync(file, 'utf8'), '', file);
  }
  r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  const { RUNNER_TEMP, ...withoutTemp } = env;
  r = start(POST, withoutTemp);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '');
  assert.equal(RUNNER_TEMP, paths.temp);
});

test('sign.mjs runs the main step and writes no state', () => {
  const { paths, env } = setup({ env: { ...noSecrets, GITHUB_EVENT_NAME: 'pull_request' } });
  const r = start(MODULE, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, `::notice::This pull request run has no dev key (${ALL_SECRETS}); its APK stays unsigned.\n`);
  assert.equal(readFileSync(paths.output, 'utf8'), 'signed=false\n');
  assert.equal(readFileSync(paths.state, 'utf8'), '');
  assert.deepEqual(readdirSync(paths.temp), []);
});

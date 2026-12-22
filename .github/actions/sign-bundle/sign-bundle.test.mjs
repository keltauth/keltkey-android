// Tests of the bundle signing action (spec play-release-build T13, design §14.1): the pure functions, and run() and
// both entry files with stub tools. Run with: node --test .github/actions/sign-bundle/sign-bundle.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { X509Certificate } from 'node:crypto';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync,
  writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  SECRET_NAMES, childEnv, cnCell, codeCell, command, decodeBase64, escapeData, isAppId, isBlank, isVersionCode,
  isVersionName, jarVerified, missingSecrets, pemBlocks, renderSummary, run,
} from './sign-bundle.mjs';

const MODULE = fileURLToPath(new URL('./sign-bundle.mjs', import.meta.url));
const POST = fileURLToPath(new URL('./post.mjs', import.meta.url));

// Public certificates of throwaway keys, made with keytool -genkeypair and keytool -exportcert -rfc; the keys were
// deleted. A: RSA 2048, CN=upload.test, O=Test (the upload keystore of the flow tests); B: EC, CN=other.test.
const CERT_A = `-----BEGIN CERTIFICATE-----
MIIC8DCCAdigAwIBAgIJAJWe2oDtrUc1MA0GCSqGSIb3DQEBDAUAMCUxDTALBgNV
BAoTBFRlc3QxFDASBgNVBAMTC3VwbG9hZC50ZXN0MCAXDTI2MTIwNjExNTczM1oY
DzIxMjYxMTEyMTE1NzMzWjAlMQ0wCwYDVQQKEwRUZXN0MRQwEgYDVQQDEwt1cGxv
YWQudGVzdDCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAOrzj3EJvLzr
Kn8yscYOQDJ0BVq/YdmbHoalDEFAKp6j924HeW25EYLDx2o8sDhL4E+tsDf8sHOA
+aPFqsl7UUy2MH2/magNOt2CbDfuzVJb5Rt1v/xJ1NUsrIezrqn0SkeM0PV58pL8
Lj1ek/kdbUjWN5rtLhcx5lNRtq6TSqwkj1fnAy2gRPqj2yBZvjSy2Xtb9PpFO7Tl
MrYdFNx+IPtpUpvNq9zPNQkMG7VIZ40+CHcLAaJGWpeIxocGwkODBGhQs4VIHwg+
GcN8KMYtIuNEWcgKJC5g6XrAenFtMvU7v4W5oIXwYpqzGBQ3RCjuBXYOYtqfNUMh
MB/y2FjBij8CAwEAAaMhMB8wHQYDVR0OBBYEFHyJRmMlk/Hahdl7alLxmZkgqnrC
MA0GCSqGSIb3DQEBDAUAA4IBAQAPI/xwYqGjMmFhkpw+uuT6o/s5qLmT2GdmUcxo
acmn/+bWgfpoeRwhB9cobWIdThLujhVBorZijOot/5QAVnEvOJSvqBHao4FSuj39
+XaMasFxwzolZbNammxe0QDKab4SkPbzxlAcXXO7AAYarZ0AJTiva9ApI47ZRgqs
tacc3J4hx6UcYRpMImpnY7GEnqLmz8ugiyk0/Va3YtTIPFPLSI6xt6jhNx0mgDgQ
1kJL+yBaVg9FYNwJqsHTnGIZGWFK7t0OxpDzXixzGKDmQlG5u8BS/Wr3EhYJsnEb
jaT4zJvtVqhL6PxlB8eTmrxGKmZe7buPoEtW9lractjScVRG
-----END CERTIFICATE-----`;
const CERT_B = `-----BEGIN CERTIFICATE-----
MIIBQjCB6aADAgECAgh35ZH07pl4HDAKBggqhkjOPQQDAzAVMRMwEQYDVQQDEwpv
dGhlci50ZXN0MCAXDTI2MTIwNjExNTczM1oYDzIxMjYxMTEyMTE1NzMzWjAVMRMw
EQYDVQQDEwpvdGhlci50ZXN0MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEjolg
BqxuSUI2o9BRsjE3dHZvLNHYpc6BQ6aVHRouq0uCu12yXhS/wxcOLDMSHnCV/ysB
2GjyVJIW6Z2/BfpyxKMhMB8wHQYDVR0OBBYEFF2/ZFYELOVtz3UiX3T98nYXKfZH
MAoGCCqGSM49BAMDA0gAMEUCIQCmq95aYAROxZXGO1hfRo1lylwYxiiG6MeKYgRT
zqONlwIgNF3WTLtosm3jLiHDkDAJ1/ikofLk/BrFS6iN+hNSE6s=
-----END CERTIFICATE-----`;
// A's fingerprint as keytool -list -v printed it on its SHA256: line.
const FP = '80:64:EE:B7:FE:50:B0:2C:07:82:C4:3F:35:6E:BD:53:2E:09:2F:7D:14:93:51:13:EF:49:B5:4F:BD:5D:14:DC';

const ALL_SECRETS = 'PLAY_UPLOAD_KEYSTORE_BASE64, PLAY_UPLOAD_KEYSTORE_PASSWORD, PLAY_UPLOAD_KEY_ALIAS';
const INPUT = 'app-release.aab';
const FILE = 'x.y-1.2.3.aab';
const OUTPUT = `signed/${FILE}`;
const SHA = '0123456789abcdef0123456789abcdef01234567';

// ---- Pure functions ----

test('escapeData and command escape %, CR and LF', () => {
  assert.equal(escapeData('a%b\rc\nd'), 'a%25b%0Dc%0Ad');
  assert.equal(escapeData('%0A'), '%250A');
  assert.equal(command('error', 'x\ny'), '::error::x%0Ay\n');
});

test('isBlank uses the whitespace of trim()', () => {
  for (const value of [undefined, '', ' \t\n\r\v\f', '\u00a0', '\u3000']) assert.equal(isBlank(value), true);
  for (const value of ['a', ' a ']) assert.equal(isBlank(value), false);
});

test('missingSecrets', () => {
  assert.deepEqual(SECRET_NAMES, ['PLAY_UPLOAD_KEYSTORE_BASE64', 'PLAY_UPLOAD_KEYSTORE_PASSWORD',
    'PLAY_UPLOAD_KEY_ALIAS']);
  const all = { PLAY_UPLOAD_KEYSTORE_BASE64: 'b', PLAY_UPLOAD_KEYSTORE_PASSWORD: 'p', PLAY_UPLOAD_KEY_ALIAS: 'a' };
  assert.deepEqual(missingSecrets(all), []);
  assert.deepEqual(missingSecrets({ PLAY_UPLOAD_KEY_ALIAS: ' \n', PLAY_UPLOAD_KEYSTORE_PASSWORD: 'p' }),
    ['PLAY_UPLOAD_KEYSTORE_BASE64', 'PLAY_UPLOAD_KEY_ALIAS']);
  assert.deepEqual(missingSecrets({}), SECRET_NAMES);
});

test('isAppId', () => {
  for (const value of ['app.keltkey', 'a_b.c1']) assert.equal(isAppId(value), true, value);
  for (const value of ['app', '1a.b', 'a-b.c', 'a..b', 'a.b\n', ' a.b', '']) assert.equal(isAppId(value), false, value);
});

test('isVersionCode', () => {
  for (const value of ['1', '10000', '1020300', '2100000000']) assert.equal(isVersionCode(value), true, value);
  for (const value of ['0', '01', '2100000001', '9999999999', '99999999999', '-1', '1.0', '1e3', ' 1', '1\n', '١',
    '']) {
    assert.equal(isVersionCode(value), false, value);
  }
});

test('isVersionName', () => {
  for (const value of ['1.2.3', 'diagnostic-3', 'a', 'A_b', 'a'.repeat(50)]) {
    assert.equal(isVersionName(value), true, value);
  }
  for (const value of ['a'.repeat(51), '.1', '-x', '_x', '1 2', '1/2', 'ä', '1.2.3\n', '']) {
    assert.equal(isVersionName(value), false, value);
  }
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

test('pemBlocks', () => {
  assert.deepEqual(pemBlocks('Owner: CN=a\n'), []);
  assert.deepEqual(pemBlocks(`Warning: x\n${CERT_A}\n`), [CERT_A]);
  assert.deepEqual(pemBlocks(`${CERT_B}\ntext\n${CERT_A}\n`), [CERT_B, CERT_A]);
});

test('jarVerified', () => {
  assert.equal(jarVerified('\njar verified.\n\nWarning: \nThis jar contains entries whose certificate chain is invalid.'),
    true);
  assert.equal(jarVerified('  jar verified.  \r\n'), true);
  for (const value of ['jar is unsigned.\n', '', 'jar verified', 'not jar verified.\n', 'jar verified. x\n']) {
    assert.equal(jarVerified(value), false, value);
  }
});

test('the test certificates', () => {
  const a = new X509Certificate(CERT_A);
  assert.equal(a.fingerprint256, FP);
  assert.equal(a.toLegacyObject().subject.CN, 'upload.test');
  assert.notEqual(new X509Certificate(CERT_B).fingerprint256, FP);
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
  const row = { file: 'x.aab', versionName: '1.2.3', versionCode: '1020300', branch: 'main', sha: SHA, cn: '`x`',
    fingerprint: FP, signed: 'yes' };
  assert.equal(renderSummary(row), '### Upload signature of x.aab\n| | |\n|---|---|\n'
    + '| Version | `1.2.3`, versionCode 1020300 |\n| Branch | `main` at `0123456` |\n| Upload certificate CN | `x` |\n'
    + `| Upload certificate SHA-256 (Play Console format) | \`${FP}\` |\n| Signed | yes |\n`);
  const failed = { ...row, branch: 'diagnostic/`1|', cn: '—', fingerprint: null, signed: '— (not signed: r)' };
  assert.equal(renderSummary(failed), '### Upload signature of x.aab\n| | |\n|---|---|\n'
    + '| Version | `1.2.3`, versionCode 1020300 |\n| Branch | `` diagnostic/`1\\| `` at `0123456` |\n'
    + '| Upload certificate CN | — |\n| Upload certificate SHA-256 (Play Console format) | — |\n'
    + '| Signed | — (not signed: r) |\n');
});

// ---- Flow tests ----

function collect() {
  const stdout = [];
  const stderr = [];
  return { stdout: (text) => stdout.push(text), stderr: (text) => stderr.push(text),
    stdoutText: () => stdout.join(''), stderrText: () => stderr.join('') };
}

// Each stub logs its arguments and dumps its environment to env.‹tool›-‹first argument›.
const stubHead = (ctl, name) => `#!/bin/sh
C='${ctl}'
printf '%s\\n' "${name} $*" >> "$C/args.log"
export -p > "$C/env.${name}-$1"
v() { read -r x < "$C/$1"; printf '%s' "$x"; }
`;

const STUBS = {
  keytool: `case "$1" in
-exportcert)
  if [ "$PLAY_UPLOAD_KEYSTORE_PASSWORD" != storepw ]; then echo 'wrong password' >&2; exit 9; fi
  prev=; ks=
  for a in "$@"; do if [ "$prev" = -keystore ]; then ks=$a; fi; prev=$a; done
  if [ ! -f "$ks" ]; then echo "no keystore $ks" >&2; exit 8; fi
  /bin/cat "$C/export.out"
  exit "$(v export.status)"
  ;;
-printcert)
  /bin/cat "$C/printcert.out"
  exit "$(v printcert.status)"
  ;;
esac
`,
  jarsigner: `case "$1" in
-verify)
  /bin/cat "$C/verify.out"
  echo 'verify stderr' >&2
  exit "$(v verify.status)"
  ;;
*)
  if [ "$PLAY_UPLOAD_KEYSTORE_PASSWORD" != storepw ]; then echo 'wrong password' >&2; exit 9; fi
  out=; in=; prev=; last=
  for a in "$@"; do if [ "$prev" = -signedjar ]; then out=$a; fi; in=$prev; prev=$a; last=$a; done
  s=$(v sign.status); if [ "$s" != 0 ]; then echo 'sign failed' >&2; exit "$s"; fi
  /bin/cp "$in" "$out" || exit 1
  echo 'sign stdout'
  echo 'sign stderr' >&2
  ;;
esac
`,
};

function writeStub(file, ctl, name) {
  writeFileSync(file, stubHead(ctl, name) + STUBS[name], { mode: 0o755 });
}

// What keytool -printcert -rfc -jarfile prints: per signer an Owner line and its PEM block.
const printcertOut = (...pems) => pems.map((pem, i) => `Signer #${i + 1}:\n\nCertificate #1:\n`
  + `Owner: ${new X509Certificate(pem).subject.split('\n').reverse().join(', ')}\n${pem}\n`).join('');

const VERIFY_OUT = '\njar verified.\n\nWarning: \nThis jar contains entries whose certificate chain is invalid.';

// A temporary workspace, runner files and stub tools. ctl overrides the stubs' behaviour files, env the environment
// (undefined removes a variable; a function gets the paths).
function setup({ ctl = {}, env = {} } = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'sign-bundle-flow-'));
  const paths = { dir, ws: join(dir, 'ws'), temp: join(dir, 'temp'), tools: join(dir, 'tools'), ctl: join(dir, 'ctl'),
    summary: join(dir, 'summary') };
  for (const folder of [paths.ws, join(paths.ws, 'unsigned'), paths.temp, paths.tools, paths.ctl]) {
    mkdirSync(folder, { recursive: true });
  }
  writeFileSync(join(paths.ws, 'unsigned', INPUT), 'AAB');
  for (const file of [paths.summary, join(paths.ctl, 'args.log')]) writeFileSync(file, '');
  const behaviour = {
    'export.status': '0', 'export.out': CERT_A, 'sign.status': '0', 'verify.status': '0', 'verify.out': VERIFY_OUT,
    'printcert.status': '0', 'printcert.out': printcertOut(CERT_A),
    ...ctl,
  };
  for (const [name, value] of Object.entries(behaviour)) {
    if (value !== undefined) writeFileSync(join(paths.ctl, name), `${value}\n`);
  }
  for (const name of ['keytool', 'jarsigner']) writeStub(join(paths.tools, name), paths.ctl, name);

  const fullEnv = {
    PATH: paths.tools, GITHUB_WORKSPACE: paths.ws, GITHUB_STEP_SUMMARY: paths.summary, RUNNER_TEMP: paths.temp,
    GITHUB_REF_NAME: 'main', GITHUB_SHA: SHA, ACTIONS_RUNTIME_TOKEN: 'runtime',
    INPUT_APPLICATION_ID: 'x.y', INPUT_VERSION_CODE: '1020300', INPUT_VERSION_NAME: '1.2.3',
    INPUT_PLAY_UPLOAD_KEYSTORE_BASE64: Buffer.from('keystore bytes').toString('base64'),
    INPUT_PLAY_UPLOAD_KEYSTORE_PASSWORD: 'storepw', INPUT_PLAY_UPLOAD_KEY_ALIAS: 'upkey',
    ...(typeof env === 'function' ? env(paths) : env),
  };
  for (const key of Object.keys(fullEnv)) if (fullEnv[key] === undefined) delete fullEnv[key];
  return { paths, env: fullEnv };
}

async function go(options) {
  const context = setup(options);
  options?.before?.(context.paths);
  const out = collect();
  const code = await run({ env: context.env, out });
  const read = (file) => (existsSync(file) ? readFileSync(file, 'utf8') : null);
  return { ...context, code, stdout: out.stdoutText(), stderr: out.stderrText(), summary: read(context.paths.summary),
    args: read(join(context.paths.ctl, 'args.log')), toolEnv: (name) => read(join(context.paths.ctl, `env.${name}`)),
    keystore: join(context.paths.temp, 'play-upload.p12'), signed: existsSync(join(context.paths.ws, 'signed')),
    aab: existsSync(join(context.paths.ws, OUTPUT)) };
}

const SIGNED = 'yes, with jarsigner (SHA256withRSA, SHA-256)';

function summary({ cn = '`upload.test`', fingerprint = FP, signed = SIGNED } = {}) {
  return renderSummary({ file: FILE, versionName: '1.2.3', versionCode: '1020300', branch: 'main', sha: SHA, cn,
    fingerprint, signed });
}

const notSigned = (reason) => `— (not signed: ${reason})`;
const FP_LINE = `Upload certificate SHA-256 (Play Console format): ${FP}\n`;

test('run signs and checks', async () => {
  const r = await go();
  assert.equal(r.code, 0);
  assert.equal(r.stdout, 'Upload keystore decoded.\nsign stdout\nsign stderr\n'
    + `${VERIFY_OUT}\nverify stderr\nSigned ${OUTPUT}.\n${FP_LINE}`);
  assert.equal(r.stderr, '');
  assert.equal(r.summary, summary());
  assert.equal(r.aab, true);
  assert.deepEqual(readdirSync(join(r.paths.ws, 'signed')), [FILE]);
  assert.equal(readFileSync(r.keystore, 'utf8'), 'keystore bytes');
  assert.equal(statSync(r.keystore).mode & 0o777, 0o600);
  const ks = r.keystore;
  assert.equal(r.args, `keytool -exportcert -rfc -keystore ${ks} -storetype PKCS12 -alias upkey -storepass:env `
    + 'PLAY_UPLOAD_KEYSTORE_PASSWORD\n'
    + `jarsigner -keystore ${ks} -storetype PKCS12 -storepass:env PLAY_UPLOAD_KEYSTORE_PASSWORD -keypass:env `
    + `PLAY_UPLOAD_KEYSTORE_PASSWORD -sigalg SHA256withRSA -digestalg SHA-256 -signedjar ${OUTPUT} unsigned/${INPUT} `
    + 'upkey\n'
    + `jarsigner -verify ${OUTPUT}\n`
    + `keytool -printcert -rfc -jarfile ${OUTPUT}\n`);
  assert.doesNotMatch(r.args, /storepw/);
  assert.doesNotMatch(r.stdout, /BEGIN CERTIFICATE|storepw|upkey/);
  for (const name of ['keytool--exportcert', 'jarsigner--keystore', 'jarsigner--verify', 'keytool--printcert']) {
    assert.doesNotMatch(r.toolEnv(name), /INPUT_|ACTIONS_|PLAY_UPLOAD_KEYSTORE_BASE64|PLAY_UPLOAD_KEY_ALIAS/, name);
  }
  for (const name of ['keytool--exportcert', 'jarsigner--keystore']) {
    assert.match(r.toolEnv(name), /PLAY_UPLOAD_KEYSTORE_PASSWORD=.storepw/, name);
  }
  for (const name of ['jarsigner--verify', 'keytool--printcert']) {
    assert.doesNotMatch(r.toolEnv(name), /PLAY_UPLOAD_KEYSTORE_PASSWORD|storepw/, name);
  }
});

test('run names the inputs in the signed file and the summary', async () => {
  const r = await go({ env: { INPUT_APPLICATION_ID: 'app.keltkey', INPUT_VERSION_NAME: 'diagnostic-3',
    INPUT_VERSION_CODE: '1020401', GITHUB_REF_NAME: 'diagnostic/camera' } });
  assert.equal(r.code, 0, r.stdout);
  assert.ok(existsSync(join(r.paths.ws, 'signed', 'app.keltkey-diagnostic-3.aab')));
  assert.equal(r.summary, renderSummary({ file: 'app.keltkey-diagnostic-3.aab', versionName: 'diagnostic-3',
    versionCode: '1020401', branch: 'diagnostic/camera', sha: SHA, cn: '`upload.test`', fingerprint: FP, signed: SIGNED }));
});

test('run counts a signer printed twice once', async () => {
  const r = await go({ ctl: { 'printcert.out': printcertOut(CERT_A, CERT_A) } });
  assert.equal(r.code, 0, r.stdout);
  assert.equal(r.summary, summary());
});

// Failures before the sign phase: one error, no summary, no tool call.
async function early(options, message) {
  const r = await go(options);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, `::error::${message}\n`);
  assert.equal(r.stderr, '');
  assert.equal(r.summary, '');
  assert.equal(r.args, '');
  assert.equal(r.signed, false);
  return r;
}

test('run fails without the secrets and prints only their names', async () => {
  const r = await early({ env: { INPUT_PLAY_UPLOAD_KEYSTORE_BASE64: '', INPUT_PLAY_UPLOAD_KEYSTORE_PASSWORD: ' ',
    INPUT_PLAY_UPLOAD_KEY_ALIAS: undefined } },
  `Missing secrets of the environment google-play: ${ALL_SECRETS}. See TECHNICAL.md, Release procedure (Google Play).`);
  assert.equal(existsSync(r.keystore), false);
});

test('run fails with one secret missing and prints no value', async () => {
  const r = await early({ env: { INPUT_PLAY_UPLOAD_KEYSTORE_PASSWORD: '\t' } },
    'Missing secrets of the environment google-play: PLAY_UPLOAD_KEYSTORE_PASSWORD. See TECHNICAL.md, Release '
      + 'procedure (Google Play).');
  assert.doesNotMatch(r.stdout, /upkey|a2V5c3RvcmUgYnl0ZXM=/);
  assert.equal(existsSync(r.keystore), false);
});

for (const [name, env, message] of [
  ['APPLICATION_ID', { INPUT_APPLICATION_ID: 'x' }, 'APPLICATION_ID is not an app id.'],
  ['a missing APPLICATION_ID', { INPUT_APPLICATION_ID: undefined }, 'APPLICATION_ID is not an app id.'],
  ['VERSION_CODE', { INPUT_VERSION_CODE: '0' }, 'VERSION_CODE is not a versionCode.'],
  ['an untrimmed VERSION_CODE', { INPUT_VERSION_CODE: '1020300 ' }, 'VERSION_CODE is not a versionCode.'],
  ['VERSION_NAME', { INPUT_VERSION_NAME: '../x' }, 'VERSION_NAME is not a version name.'],
  ['a missing VERSION_NAME', { INPUT_VERSION_NAME: undefined }, 'VERSION_NAME is not a version name.'],
]) {
  test(`run fails on ${name}`, async () => {
    const r = await early({ env }, message);
    assert.equal(existsSync(r.keystore), false);
  });
}

test('run fails on invalid Base64 and writes nothing', async () => {
  const r = await early({ env: { INPUT_PLAY_UPLOAD_KEYSTORE_BASE64: 'not base64!' } },
    'PLAY_UPLOAD_KEYSTORE_BASE64 is not valid Base64.');
  assert.deepEqual(readdirSync(r.paths.temp), []);
});

test('run fails when the keystore file already exists', async () => {
  const r = await go({ before: (paths) => writeFileSync(join(paths.temp, 'play-upload.p12'), 'old') });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /^::error::The sign action failed: EEXIST: [^\n]+\n$/);
  assert.ok(r.stderr.length > 0);
  assert.equal(readFileSync(r.keystore, 'utf8'), 'old');
  assert.equal(r.summary, '');
  assert.equal(r.args, '');
});

// Failures of the sign phase: the annotation, then the summary, then the fingerprint line when it is known; signed/
// is deleted.
async function failing(options, { message, unexpected = false, fingerprint = true }) {
  const r = await go(options);
  assert.equal(r.code, 1);
  const annotation = `::error::${message}\n`;
  assert.ok(r.stdout.includes(annotation), r.stdout);
  assert.ok(r.stdout.endsWith(annotation + (fingerprint ? FP_LINE : '')), r.stdout);
  assert.equal(r.summary, summary({ fingerprint: fingerprint ? FP : null, cn: fingerprint ? '`upload.test`' : '—',
    signed: notSigned(unexpected ? 'the job failed' : message) }));
  assert.equal(r.signed, false);
  return r;
}

for (const [name, before] of [
  ['two files', (paths) => writeFileSync(join(paths.ws, 'unsigned', 'b.aab'), '')],
  ['a dot-file', (paths) => writeFileSync(join(paths.ws, 'unsigned', '.hidden'), '')],
  ['another name', (paths) => {
    rmSync(join(paths.ws, 'unsigned', INPUT));
    writeFileSync(join(paths.ws, 'unsigned', 'other.aab'), '');
  }],
  ['no folder unsigned', (paths) => rmSync(join(paths.ws, 'unsigned'), { recursive: true })],
]) {
  test(`run fails when the artifact holds ${name}`, async () => {
    const r = await failing({ before }, { message: `The artifact does not hold exactly ${INPUT}.`,
      fingerprint: false });
    assert.equal(r.args, '');
  });
}

test('run fails when keytool cannot read the keystore', async () => {
  const r = await failing({ ctl: { 'export.status': '1', 'export.out': 'keytool error: wrong alias' } },
    { message: 'keytool could not read the upload certificate from the keystore; check PLAY_UPLOAD_KEY_ALIAS and '
      + 'PLAY_UPLOAD_KEYSTORE_PASSWORD.', fingerprint: false });
  assert.doesNotMatch(r.stdout, /keytool error/);
  assert.doesNotMatch(r.args, /^jarsigner /m);
});

test('run fails when keytool prints no certificate', async () => {
  const r = await failing({ ctl: { 'export.out': 'Warning: no certificate' } },
    { message: 'keytool printed no certificate for the upload keystore.', fingerprint: false });
  assert.doesNotMatch(r.stdout, /Warning/);
});

test('run fails when jarsigner cannot sign, and prints its message', async () => {
  const r = await failing({ ctl: { 'sign.status': '1' } }, { message: `jarsigner could not sign ${INPUT}. The upload `
    + 'key must be an RSA key (TECHNICAL.md, Release procedure (Google Play)).' });
  assert.ok(r.stdout.includes('sign failed\n'));
  assert.doesNotMatch(r.args, /-verify/);
});

test('run fails when jarsigner -verify fails, and prints its output', async () => {
  const r = await failing({ ctl: { 'verify.status': '1' } },
    { message: `jarsigner could not verify ${OUTPUT}.` });
  assert.ok(r.stdout.includes(`${VERIFY_OUT}\nverify stderr\n`));
  assert.doesNotMatch(r.args, /-printcert/);
});

test('run fails when jarsigner -verify exits 0 without "jar verified."', async () => {
  const r = await failing({ ctl: { 'verify.out': 'jar is unsigned.' } },
    { message: `jarsigner could not verify ${OUTPUT}.` });
  assert.ok(r.stdout.includes('jar is unsigned.\nverify stderr\n'));
});

test('run fails when keytool cannot read the signers', async () => {
  await failing({ ctl: { 'printcert.status': '1' } }, { message: `keytool could not read the signers of ${OUTPUT}.` });
});

for (const [name, pems, message] of [
  ['two signers', [CERT_A, CERT_B], `${OUTPUT} has 2 signing certificates; expected one.`],
  ['no signer', [], `${OUTPUT} has 0 signing certificates; expected one.`],
  ['a different signer', [CERT_B], `${OUTPUT} is not signed with the upload keystore's certificate.`],
]) {
  test(`run fails on ${name}`, async () => {
    const r = await failing({ ctl: { 'printcert.out': printcertOut(...pems) } }, { message });
    assert.doesNotMatch(r.stdout, /BEGIN CERTIFICATE/);
  });
}

test('run reports an exception of the sign phase before the summary', async () => {
  const r = await go({ before: (paths) => writeFileSync(join(paths.ws, 'signed'), '') });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /\n::error::The sign action failed: [^\n]+\nUpload certificate SHA-256 [^\n]+\n$/);
  assert.ok(r.stdout.endsWith(FP_LINE));
  assert.ok(r.stderr.length > 0);
  assert.equal(r.summary, summary({ signed: notSigned('the job failed') }));
  assert.equal(r.signed, false);
  assert.doesNotMatch(r.args, /^jarsigner /m);
});

test('run reports a broken certificate from keytool -printcert', async () => {
  const r = await go({ ctl: { 'printcert.out': '-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----' } });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /\n::error::The sign action failed: [^\n]+\nUpload certificate SHA-256 [^\n]+\n$/);
  assert.equal(r.summary, summary({ signed: notSigned('the job failed') }));
  assert.equal(r.signed, false);
});

// A tool that cannot be started fails at its first call, after the keystore is written.
async function missingTool(options, message, fingerprint) {
  const r = await failing(options, { message, unexpected: true, fingerprint });
  assert.equal(existsSync(r.keystore), true);
  assert.equal(r.stderr, '');
  assert.doesNotMatch(r.stdout, /The sign action failed/);
  return r;
}

test('run fails when keytool is not on PATH', async () => {
  const r = await missingTool({ before: (paths) => rmSync(join(paths.tools, 'keytool')) },
    'keytool is missing on this runner image (not on PATH).', false);
  assert.equal(r.args, '');
});

test('run fails when jarsigner is not on PATH', async () => {
  const r = await missingTool({ before: (paths) => rmSync(join(paths.tools, 'jarsigner')) },
    'jarsigner is missing on this runner image (not on PATH).', true);
  assert.match(r.args, /^keytool -exportcert /);
  assert.doesNotMatch(r.args, /^jarsigner /m);
});

test('run fails when jarsigner is not executable', async () => {
  await missingTool({ before: (paths) => chmodSync(join(paths.tools, 'jarsigner'), 0o644) },
    'jarsigner is missing on this runner image (not on PATH).', true);
});

// ---- Entry files ----

function start(file, env) {
  const result = spawnSync(process.execPath, [file], { env, encoding: 'utf8' });
  return { code: result.status, stdout: result.stdout };
}

const REMOVED = 'Upload keystore removed, if there was one.\n';

test('sign-bundle.mjs runs the main step', () => {
  let { paths, env } = setup();
  let r = start(MODULE, env);
  assert.equal(r.code, 0, r.stdout);
  assert.ok(r.stdout.endsWith(`Signed ${OUTPUT}.\n${FP_LINE}`));
  assert.ok(existsSync(join(paths.ws, OUTPUT)));
  ({ paths, env } = setup({ env: { INPUT_PLAY_UPLOAD_KEY_ALIAS: '' } }));
  r = start(MODULE, env);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '::error::Missing secrets of the environment google-play: PLAY_UPLOAD_KEY_ALIAS. See '
    + 'TECHNICAL.md, Release procedure (Google Play).\n');
  assert.deepEqual(readdirSync(paths.temp), []);
});

test('post.mjs only removes the keystore', () => {
  const { paths, env } = setup();
  const keystore = join(paths.temp, 'play-upload.p12');
  writeFileSync(keystore, 'k');
  let r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  assert.equal(existsSync(keystore), false);
  for (const file of [join(paths.ctl, 'args.log'), paths.summary]) assert.equal(readFileSync(file, 'utf8'), '', file);
  assert.deepEqual(readdirSync(join(paths.ws, 'unsigned')), [INPUT]);
  r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  const { RUNNER_TEMP, ...withoutTemp } = env;
  r = start(POST, withoutTemp);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '');
  assert.equal(RUNNER_TEMP, paths.temp);
});

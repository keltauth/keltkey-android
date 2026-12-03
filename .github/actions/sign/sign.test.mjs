// Tests of the signing action (sign-javascript-action M8, T10): the pure functions, and run(), post() and the entry
// with stub tools and a stub fetch. Run with: node --test .github/actions/sign/sign.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, statSync, symlinkSync, writeFileSync }
  from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  STARTED, childEnv, cnCell, codeCell, command, decodeBase64, developerRow, dnCns, escapeData, isAppId, isBlank,
  isPostStart, keytoolFingerprint, listLines, markStart, playFormat, post, releaseRow, renderSummary, run,
  secretsDecision, signerCerts,
} from './sign.mjs';

const MODULE = fileURLToPath(new URL('./sign.mjs', import.meta.url));
const HEX = Array.from({ length: 32 }, (_, i) => (i * 7 + 3).toString(16).padStart(2, '0')).join('');
const FP = playFormat(HEX);
const OTHER_HEX = 'ff'.repeat(32);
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

test('isBlank is true only for ASCII whitespace', () => {
  for (const value of [undefined, '', ' \t\n\r\v\f']) assert.equal(isBlank(value), true);
  for (const value of ['a', ' a ', '\u2003', '\u00a0']) assert.equal(isBlank(value), false);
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

test('isPostStart', () => {
  const dir = mkdtempSync(join(tmpdir(), 'sign-post-'));
  assert.equal(isPostStart({ STATE_isPost: 'true' }), true);
  assert.equal(isPostStart({ RUNNER_TEMP: dir }), false);
  assert.equal(isPostStart({}), false);
  writeFileSync(join(dir, STARTED), '');
  assert.equal(isPostStart({ RUNNER_TEMP: dir }), true);
});

test('markStart', () => {
  const dir = mkdtempSync(join(tmpdir(), 'sign-mark-'));
  const state = join(dir, 'state');
  let out = collect();
  assert.equal(markStart({ env: { RUNNER_TEMP: dir, GITHUB_STATE: state }, out }), true);
  assert.equal(readFileSync(join(dir, STARTED), 'utf8'), '');
  assert.equal(statSync(join(dir, STARTED)).mode & 0o777, 0o600);
  assert.equal(readFileSync(state, 'utf8'), 'isPost=true\n');
  assert.equal(out.stdoutText(), '');

  out = collect();
  assert.equal(markStart({ env: { RUNNER_TEMP: dir, GITHUB_STATE: state }, out }), false);
  assert.match(out.stdoutText(), /^::error::The sign action could not mark its start: .+\n$/);

  const other = mkdtempSync(join(tmpdir(), 'sign-mark-'));
  out = collect();
  assert.equal(markStart({ env: { GITHUB_STATE: join(other, 'state') }, out }), false);
  assert.equal(out.stdoutText(), '::error::The runner did not set RUNNER_TEMP.\n');
  assert.equal(readFileSync(join(other, 'state'), 'utf8'), 'isPost=true\n');

  out = collect();
  assert.equal(markStart({ env: { RUNNER_TEMP: other }, out }), false);
  assert.equal(out.stdoutText(), '::error::The runner did not set GITHUB_STATE.\n');
  assert.equal(existsSync(join(other, STARTED)), true);
});

test('isAppId', () => {
  for (const value of ['app.keltkey', 'a_b.c1']) assert.equal(isAppId(value), true, value);
  for (const value of ['app', '1a.b', 'a-b.c', 'a..b', 'a.b\n']) assert.equal(isAppId(value), false, value);
});

test('listLines', () => {
  assert.deepEqual(listLines('# comment\n\nA\n  B \t\nC\r\n  # x\n\u00a0D\nlast'), ['A', 'B', 'C', '\u00a0D', 'last']);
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

test('keytoolFingerprint', () => {
  const sha1 = Array(20).fill('AB').join(':');
  assert.equal(keytoolFingerprint(`Alias name: k\nCertificate fingerprints:\n\t SHA1: ${sha1}\n\t SHA256: ${FP}\n`), FP);
  assert.equal(keytoolFingerprint(`\tSHA256: ${FP}`), FP);
  assert.equal(keytoolFingerprint(`SHA256: ${FP.toLowerCase()}`), null);
  assert.equal(keytoolFingerprint(`SHA256: ${FP}\r\n`), null);
  assert.equal(keytoolFingerprint(`SHA256: ${FP}\nSHA256: ${playFormat(OTHER_HEX)}\n`), FP);
  assert.equal(keytoolFingerprint('nothing\n'), null);
});

test('signerCerts and playFormat', () => {
  const lines = (prefix, hex, dn) => `${prefix} certificate DN: ${dn}\n${prefix} certificate SHA-256 digest: ${hex}\n`
    + `${prefix} certificate SHA-1 digest: ${'ab'.repeat(20)}\n`;
  assert.deepEqual(signerCerts(lines('Signer #1', HEX, 'CN=a') + lines('V3 Signer:', HEX, 'CN=a')),
    { digests: [HEX], dns: ['CN=a'] });
  assert.deepEqual(signerCerts(lines('Signer #1', HEX, 'CN=a') + lines('Signer #2', OTHER_HEX, 'CN=b')),
    { digests: [HEX, OTHER_HEX], dns: ['CN=a', 'CN=b'] });
  assert.deepEqual(signerCerts(lines('V3.1 Signer:', HEX, 'CN=a')), { digests: [HEX], dns: ['CN=a'] });
  assert.deepEqual(signerCerts(`Signer #1 certificate DN: \nSigner #1 certificate SHA-256 digest: ${HEX}`).dns, []);
  assert.deepEqual(signerCerts('Signer #1 certificate DN: CN=a\u2028b\n').dns, ['CN=a\u2028b']);
  assert.equal(playFormat('0a1b'), '0A:1B');
});

test('dnCns reads RFC 1779 DNs as the awk program did', () => {
  const cases = [
    ['C=US, O=Android, CN=Android Debug', ['Android Debug']],
    ['CN=app.keltkey.dev', ['app.keltkey.dev']],
    ['cn=a', ['a']],
    [' CN =x', ['x']],
    ['CN="a, \\"b\\" \\\\ c", O=x', ['a, "b" \\ c']],
    ['CN=a\\, b', ['a, b']],
    ['CN=a+CN=b', ['a', 'b']],
    ['CN=a  , O=b', ['a']],
    ['CN=a\\ ', ['a']],
    ['O=x', []],
    ['CN', ['']],
    ['CN="unterminated', ['unterminated']],
    ['CN=\\', ['']],
  ];
  for (const [dn, expected] of cases) assert.deepEqual(dnCns(dn), expected, dn);
});

test('codeCell and cnCell', () => {
  assert.equal(codeCell('a'), '`a`');
  assert.equal(codeCell('a`b'), '`` a`b ``');
  assert.equal(codeCell('a``b'), '``` a``b ```');
  assert.equal(codeCell('a|b'), '`a\\|b`');
  assert.equal(cnCell('O=x'), '— (the DN has no CN)');
  assert.equal(cnCell('CN=a+CN=b|c'), '`a`, `b\\|c`');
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
  const env = { INPUT_X: '1', ACTIONS_RUNTIME_TOKEN: '2', STATE_isPost: 'true', PATH: '/p', JAVA_HOME: '/j' };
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

const verifyOut = (entries) => entries.map(([n, hex, dn]) => `Signer #${n} certificate DN: ${dn}\n`
  + `Signer #${n} certificate SHA-256 digest: ${hex}\nSigner #${n} certificate SHA-1 digest: ${'ab'.repeat(20)}\n`)
  .join('');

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
    'sign.status': '0', 'verify.status': '0', 'verify.out': verifyOut([[1, HEX, 'CN=x.y.dev, O=Test']]),
    'keytool.status': '0',
    'keytool.out': `Alias name: devkey\nCertificate fingerprints:\n\t SHA1: ${Array(20).fill('AB').join(':')}\n`
      + `\t SHA256: ${FP}\nSignature algorithm name: SHA256withRSA\n`,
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
  const fetch = async (url, init) => {
    requests.push({ url, init });
    const path = new URL(url).pathname.replace(/^\/repos\/o\/r\/contents\//, '');
    const response = responses[path];
    return response ? response() : new Response(JSON.stringify({ message: 'Not Found' }), { status: 404 });
  };
  return { paths, env: fullEnv, fetch, requests };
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
  assert.match(r.args, /^apksigner sign --ks .*keltkey-dev\.jks --ks-key-alias devkey --ks-pass /m);
  for (const name of ['aapt2-dump', 'zipalign--c', 'apksigner-verify']) {
    assert.doesNotMatch(r.toolEnv(name), /KELTKEY_DEV_|INPUT_|ACTIONS_/, name);
  }
  for (const name of ['keytool--list', 'apksigner-sign']) {
    assert.doesNotMatch(r.toolEnv(name), /INPUT_|ACTIONS_|KELTKEY_DEV_KEYSTORE_BASE64|KELTKEY_DEV_KEY_ALIAS/, name);
  }
  assert.doesNotMatch(r.toolEnv('keytool--list'), /KELTKEY_DEV_KEY_PASSWORD/);
});

for (const [name, env, message] of [
  ['VARIANT', { INPUT_VARIANT: 'x' }, 'The input VARIANT is x, not logging or nolog.'],
  ['BUILD_TOOLS', { INPUT_BUILD_TOOLS: 'bt' }, 'The input BUILD_TOOLS is not an absolute path.'],
  ['GITHUB_SHA', { GITHUB_SHA: undefined }, 'The runner did not set GITHUB_SHA.'],
  ['TOKEN', { INPUT_TOKEN: '' }, 'The input TOKEN is empty.'],
]) {
  test(`run fails on an invalid ${name}`, async () => {
    const r = await go({ env });
    assert.equal(r.code, 1);
    assert.equal(r.stdout, `::error::${message}\n`);
    assert.equal(r.output, '');
    assert.equal(r.args, '');
    assert.equal(r.requests.length, 0);
  });
}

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

test('run fails on a missing build tool', async () => {
  const r = await go({ before: (paths) => chmodSync(join(paths.bt, 'zipalign'), 0o644) });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, `::error::${r.paths.bt}/zipalign is missing on this runner image.\n`);
  assert.equal(r.requests.length, 0);
});

test('run fails when keytool is neither on PATH nor in JAVA_HOME', async () => {
  const empty = mkdtempSync(join(tmpdir(), 'sign-empty-'));
  const message = '::error::keytool is missing on this runner image (neither on PATH nor in $JAVA_HOME/bin).\n';
  for (const env of [{ PATH: empty, JAVA_HOME: empty }, { PATH: empty }]) {
    const r = await go({ env });
    assert.equal(r.code, 1);
    assert.equal(r.stdout, message);
  }
});

test('run uses keytool from JAVA_HOME/bin and a symlink on PATH', async () => {
  const empty = mkdtempSync(join(tmpdir(), 'sign-empty-'));
  let r = await go({ env: (paths) => ({ PATH: empty, JAVA_HOME: join(paths.dir, 'jdk') }), before: (paths) => {
    mkdirSync(join(paths.dir, 'jdk', 'bin'), { recursive: true });
    writeStub(join(paths.dir, 'jdk', 'bin', 'keytool'), paths.ctl, 'keytool');
  } });
  assert.equal(r.code, 0, r.stdout);
  assert.match(r.args, /^keytool -list -v -keystore /m);
  r = await go({ env: (paths) => ({ PATH: join(paths.dir, 'link') }), before: (paths) => {
    mkdirSync(join(paths.dir, 'link'));
    symlinkSync(join(paths.kt, 'keytool'), join(paths.dir, 'link', 'keytool'));
  } });
  assert.equal(r.code, 0, r.stdout);
});

test('run fails on an invalid APPLICATION_ID', async () => {
  const r = await go({ env: { INPUT_APPLICATION_ID: 'x' } });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '::error::APPLICATION_ID is not an app id.\n');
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
    `Could not read ${DEV_LIST} at abc123: HTTP 404: Not Found`],
  ['fetch throwing', { [DEV_LIST]: () => { throw new TypeError('fetch failed', { cause: new Error('ENOTFOUND') }); } },
    `Could not read ${DEV_LIST} at abc123: fetch failed (ENOTFOUND)`],
  ['a 500 without JSON', { [RELEASE_LIST]: text('<html>', 500) }, `Could not read ${RELEASE_LIST} at abc123: HTTP 500`],
  ['a body that cannot be read', { [DEV_LIST]: () => ({ status: 200, arrayBuffer: () => Promise.reject(new Error('reset')) }) },
    `Could not read ${DEV_LIST} at abc123: reset`],
]) {
  test(`run fails on ${name}`, async () => {
    const r = await go({ lists });
    assert.equal(r.code, 1);
    assert.equal(r.stdout.split('\n').at(-2), `::error::${message}`);
    assert.equal(r.summary, '');
    assert.equal(r.args, '');
  });
}

test('run fails on invalid Base64', async () => {
  const r = await go({ env: { INPUT_KELTKEY_DEV_KEYSTORE_BASE64: 'not base64!' } });
  assert.equal(r.code, 1);
  assert.equal(r.stdout.split('\n').at(-2), '::error::KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64.');
  assert.equal(existsSync(join(r.paths.temp, 'keltkey-dev.jks')), false);
  assert.equal(r.summary, '');
});

// Failures of the sign phase: the annotation, then the summary, then the fingerprint line when it is known.
async function failing(options, { message, unexpected = false, fingerprint = true, signedWith, ...row }) {
  const r = await go(options);
  assert.equal(r.code, 1);
  const annotation = `::error::${message}\n`;
  assert.ok(r.stdout.includes(annotation), r.stdout);
  assert.ok(r.stdout.endsWith(annotation + (fingerprint ? FP_LINE : '')), r.stdout);
  assert.equal(r.summary, summary({ fingerprint: fingerprint ? FP : null, cn: '—', onList: fingerprint ? 'yes' : '—',
    signedWith: signedWith ?? notSigned(unexpected ? 'the job failed' : message), ...row }));
  assert.equal(r.signed, false);
  assert.equal(r.output, '');
  return r;
}

test('run fails when the artifact holds two files, and ignores a dot-file', async () => {
  const r = await failing({ before: (paths) => writeFileSync(join(paths.ws, 'unsigned', 'b.apk'), '') },
    { message: `The artifact does not hold exactly ${INPUT}.`, fingerprint: false });
  assert.equal(r.args, '');
  const ok = await go({ before: (paths) => writeFileSync(join(paths.ws, 'unsigned', '.hidden'), '') });
  assert.equal(ok.code, 0);
});

test('run fails on a package mismatch', async () => {
  await failing({ ctl: { package: 'other' } },
    { message: `${INPUT}'s package is other, not x.y.dev.`, fingerprint: false });
});

test('run fails when aapt2 fails', async () => {
  const r = await failing({ ctl: { 'aapt2.status': '1', 'aapt2.stderr': 'bad apk' } },
    { message: `aapt2 could not read unsigned/${INPUT}.`, unexpected: true, fingerprint: false });
  assert.ok(r.stdout.includes(`bad apk\n::error::aapt2 could not read unsigned/${INPUT}.\n`));
});

test('run fails on a key that is not on the dev list', async () => {
  const message = `x.y.dev would be signed with ${FP}, which is not on ${DEV_LIST}; add the fingerprint there (with `
    + 'its proof) or use the right key.';
  const r = await failing({ lists: { [DEV_LIST]: text(`${playFormat(OTHER_HEX)}\n`) } }, { message, onList: 'no' });
  assert.doesNotMatch(r.args, /apksigner|zipalign/);
});

test('run fails when keytool fails or prints no fingerprint', async () => {
  await failing({ ctl: { 'keytool.status': '1' } },
    { message: 'keytool could not read the dev keystore.', fingerprint: false });
  await failing({ ctl: { 'keytool.out': 'SHA1: AB' } },
    { message: 'keytool printed no SHA-256 fingerprint for the dev keystore.', fingerprint: false });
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
  assert.ok(r.stdout.includes('Signer #1 certificate DN: CN=x.y.dev, O=Test\n'));
  assert.ok(r.stdout.includes('verify stderr\n'));
});

for (const [name, entries, message] of [
  ['two signers', [[1, HEX, 'CN=a'], [2, OTHER_HEX, 'CN=a']], `${OUTPUT} has 2 signing certificates; expected one.`],
  ['a different signer', [[1, OTHER_HEX, 'CN=a']], `${OUTPUT} is not signed with the dev keystore's certificate.`],
  ['two DNs', [[1, HEX, 'CN=a'], [2, HEX, 'CN=b']], `Expected one signing certificate DN in ${OUTPUT}.`],
]) {
  test(`run fails on ${name}`, async () => {
    await failing({ ctl: { 'verify.out': verifyOut(entries) } },
      { message, onList: 'yes', signedWith: 'dev keystore' });
  });
}

test('run fails on a misaligned output', async () => {
  await failing({ ctl: { 'zipalign.out.status': '1' } }, { message: `${OUTPUT} is not aligned for 16 KB pages `
    + '(zipalign -c -P 16 -v 4).', onList: 'yes', signedWith: 'dev keystore', cn: '`x.y.dev`' });
});

test('run signs a DN without CN', async () => {
  const r = await go({ ctl: { 'verify.out': verifyOut([[1, HEX, 'O=Test']]) } });
  assert.equal(r.code, 0);
  assert.equal(r.summary, summary({ cn: '— (the DN has no CN)' }));
});

test('run warns about a blank developer variable', async () => {
  const r = await go({ env: { INPUT_DEVELOPER_EMAIL: ' ' } });
  assert.equal(r.code, 0);
  assert.ok(r.stdout.includes('::warning::The APK is signed with the dev keystore, but DEVELOPER_EMAIL is not set; its '
    + 'privacy policy names no developer.\n::notice::'));
  assert.equal(r.summary, summary({ developer: 'not set: DEVELOPER_EMAIL' }));
});

test('run gives no notice for a release list with two fingerprints', async () => {
  const r = await go({ lists: { [RELEASE_LIST]: text(`# Play\n${FP}\n${playFormat(OTHER_HEX)}\n`) } });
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

test('post removes the keystore', () => {
  const dir = mkdtempSync(join(tmpdir(), 'sign-post-'));
  writeFileSync(join(dir, 'keltkey-dev.jks'), 'k');
  let out = collect();
  assert.equal(post({ env: { RUNNER_TEMP: dir }, out }), 0);
  assert.equal(out.stdoutText(), 'Dev keystore removed.\n');
  assert.equal(existsSync(join(dir, 'keltkey-dev.jks')), false);
  out = collect();
  assert.equal(post({ env: { RUNNER_TEMP: dir }, out }), 0);
  assert.equal(out.stdoutText(), 'No dev keystore to remove.\n');
  out = collect();
  assert.equal(post({ env: {}, out }), 1);
  assert.equal(out.stdoutText(), '::error::The runner did not set RUNNER_TEMP.\n');
});

// ---- Entry ----

function start(env) {
  const result = spawnSync(process.execPath, [MODULE], { env, encoding: 'utf8' });
  return { code: result.status, stdout: result.stdout };
}

function entryDir() {
  const dir = mkdtempSync(join(tmpdir(), 'sign-entry-'));
  const temp = join(dir, 'temp');
  mkdirSync(temp);
  writeFileSync(join(temp, 'keltkey-dev.jks'), 'k');
  writeFileSync(join(dir, 'state'), '');
  return { dir, temp, state: join(dir, 'state'), keystore: join(temp, 'keltkey-dev.jks') };
}

test('the entry runs the post step with STATE_isPost', () => {
  const d = entryDir();
  const r = start({ RUNNER_TEMP: d.temp, GITHUB_STATE: d.state, STATE_isPost: 'true' });
  assert.equal(r.code, 0);
  assert.equal(r.stdout, 'Dev keystore removed.\n');
  assert.equal(existsSync(d.keystore), false);
  assert.equal(existsSync(join(d.temp, STARTED)), false);
  assert.equal(readFileSync(d.state, 'utf8'), '');
});

test('the entry runs the post step when the start marker exists', () => {
  const d = entryDir();
  writeFileSync(join(d.temp, STARTED), '');
  const r = start({ RUNNER_TEMP: d.temp, GITHUB_STATE: d.state });
  assert.equal(r.code, 0);
  assert.equal(r.stdout, 'Dev keystore removed.\n');
  assert.equal(readFileSync(d.state, 'utf8'), '');
});

test('the entry marks its start before the main phases', () => {
  const d = entryDir();
  const r = start({ RUNNER_TEMP: d.temp, GITHUB_STATE: d.state });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '::error::The runner did not set GITHUB_WORKSPACE.\n');
  assert.equal(existsSync(join(d.temp, STARTED)), true);
  assert.equal(readFileSync(d.state, 'utf8'), 'isPost=true\n');
  assert.equal(existsSync(d.keystore), true);
});

test('the entry runs no phase when it cannot mark its start', () => {
  const d = entryDir();
  let r = start({ RUNNER_TEMP: d.temp });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '::error::The runner did not set GITHUB_STATE.\n');
  assert.equal(existsSync(join(d.temp, STARTED)), true);
  r = start({ RUNNER_TEMP: d.temp });
  assert.equal(r.code, 0);
  assert.equal(r.stdout, 'Dev keystore removed.\n');
});

// The signing jobs' logic (spec sign-javascript-action): a JavaScript action of the repository (M1) on Node.js
// built-ins only (M2), running every tool with execFile and the passwords only in the tool's environment (M3). The
// runner starts this file as both the main step and the post step; the post step only removes the keystore (M6).
import { accessSync, appendFileSync, chmodSync, constants, existsSync, mkdirSync, readdirSync, realpathSync, rmSync,
  statSync, writeFileSync } from 'node:fs';
import { basename, isAbsolute, join } from 'node:path';
import { execFile } from 'node:child_process';
import { fileURLToPath } from 'node:url';

export const SECRET_NAMES = ['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_ALIAS',
  'KELTKEY_DEV_KEY_PASSWORD'];
export const STARTED = 'keltkey-sign-started';
const KEYSTORE = 'keltkey-dev.jks';
const RUNNER_VARIABLES = ['GITHUB_WORKSPACE', 'GITHUB_OUTPUT', 'GITHUB_STEP_SUMMARY', 'RUNNER_TEMP', 'GITHUB_API_URL',
  'GITHUB_REPOSITORY', 'GITHUB_SHA', 'GITHUB_EVENT_NAME'];
const defaultOut = { stdout: (text) => process.stdout.write(text), stderr: (text) => process.stderr.write(text) };

// ---- Pure functions ----

// The ASCII whitespace of [[:space:]], in every locale.
const SPACE = ' \\t\\n\\r\\v\\f';
const LEADING_SPACE = new RegExp(`^[${SPACE}]+`);
const TRAILING_SPACE = new RegExp(`[${SPACE}]+$`);

export function isBlank(value) {
  return value === undefined || value === null || new RegExp(`^[${SPACE}]*$`).test(value);
}

export function escapeData(text) {
  return String(text).replaceAll('%', '%25').replaceAll('\r', '%0D').replaceAll('\n', '%0A');
}

export function command(kind, message) {
  return `::${kind}::${escapeData(message)}\n`;
}

export function secretsDecision(inputs, eventName) {
  const missing = SECRET_NAMES.filter((name) => isBlank(inputs[name]));
  if (missing.length === 0) return { missing, skip: false, kind: null, message: null };
  const names = missing.join(', ');
  if (eventName === 'pull_request') {
    return { missing, skip: true, kind: 'notice',
      message: `This pull request run has no dev key (${names}); its APK stays unsigned.` };
  }
  return { missing, skip: false, kind: 'error', message: `Missing repository secrets: ${names}. See FORKING.md.` };
}

export function isAppId(value) {
  return /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$/.test(value);
}

// The line rule of the build: trimmed, without comments and blank lines.
export function listLines(text) {
  return text.split('\n')
    .map((line) => line.replace(LEADING_SPACE, '').replace(TRAILING_SPACE, ''))
    .filter((line) => line !== '' && !line.startsWith('#'));
}

export function releaseRow(text) {
  if (text === null) return 'no folder';
  const count = listLines(text).length;
  if (count === 0) {
    return 'empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, '
      + '*Release procedure*)';
  }
  return `${count} fingerprints`;
}

export function developerRow(name, email) {
  const unset = [['DEVELOPER_NAME', name], ['DEVELOPER_EMAIL', email]]
    .filter(([, value]) => isBlank(value)).map(([key]) => key);
  return { unset, cell: unset.length === 0 ? 'both set' : `not set: ${unset.join(', ')}` };
}

export function keytoolFingerprint(output) {
  const pattern = new RegExp(`^[${SPACE}]*SHA256: ([0-9A-F]{2}(?::[0-9A-F]{2}){31})$`);
  for (const line of output.split('\n')) {
    const match = pattern.exec(line);
    if (match) return match[1];
  }
  return null;
}

export function signerCerts(output) {
  const digests = new Set();
  const dns = new Set();
  for (const line of output.split('\n')) {
    const digest = /^(?:Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$/.exec(line);
    if (digest) digests.add(digest[1]);
    const dn = /^(?:Signer #[0-9]+|V[0-9.]+ Signer:) certificate DN: (.*)$/s.exec(line);
    if (dn && dn[1] !== '') dns.add(dn[1]);
  }
  return { digests: [...digests], dns: [...dns] };
}

export function playFormat(hex) {
  return hex.toUpperCase().replace(/(..)/g, '$1:').replace(/:$/, '');
}

// The CN values of a DN. apksigner prints the DN in RFC 1779 style ("C=US, O=Android, CN=Android Debug"):
// attributes separated by "," or "+", a value with special characters in double quotes with \" and \\ escaped; a
// backslash escape outside quotes is read as well.
export function dnCns(dn) {
  const s = dn;
  const n = s.length;
  const ch = (k) => s.charAt(k);
  const result = [];
  let i = 0;
  while (i < n) {
    let key = '';
    while (i < n && ch(i) !== '=') { key += ch(i); i++; }
    i++;
    while (i < n && ch(i) === ' ') i++;
    let val = '';
    if (ch(i) === '"') {
      i++;
      while (i < n && ch(i) !== '"') {
        if (ch(i) === '\\') i++;
        val += ch(i); i++;
      }
      while (i < n && ch(i) !== ',' && ch(i) !== '+') i++;
    } else {
      while (i < n && ch(i) !== ',' && ch(i) !== '+') {
        if (ch(i) === '\\') i++;
        val += ch(i); i++;
      }
      val = val.replace(/ +$/, '');
    }
    i++;
    key = key.replace(/^ +| +$/g, '');
    if (key.toUpperCase() === 'CN') result.push(val);
  }
  return result;
}

// A value as a Markdown code span in a table cell: the fence is longer than any backtick run in it, | is escaped.
export function codeCell(value) {
  let fence = '`';
  while (value.includes(fence)) fence += '`';
  const span = fence.length === 1 ? fence + value + fence : `${fence} ${value} ${fence}`;
  return span.replaceAll('|', '\\|');
}

export function cnCell(dn) {
  const cns = dnCns(dn);
  return cns.length === 0 ? '— (the DN has no CN)' : cns.map(codeCell).join(', ');
}

export function renderSummary({ file, cn, fingerprint, signedWith, onList, devList, release, developer }) {
  return [
    `### Signing certificate of ${file}`,
    '| | |',
    '|---|---|',
    `| Certificate CN | ${cn} |`,
    `| SHA-256 (Play Console format) | ${fingerprint ? `\`${fingerprint}\`` : '—'} |`,
    `| Signed with | ${signedWith} |`,
    `| On the list ${devList} | ${onList} |`,
    `| Release list | ${release} |`,
    `| Developer variables | ${developer} |`,
  ].map((line) => `${line}\n`).join('');
}

export function decodeBase64(text) {
  const value = text.replaceAll('\n', '');
  if (!/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(value)) return null;
  return Buffer.from(value, 'base64');
}

export function childEnv(env, extra = {}) {
  const result = {};
  for (const [key, value] of Object.entries(env)) {
    if (!/^(INPUT|ACTIONS|STATE)_/.test(key)) result[key] = value;
  }
  return { ...result, ...extra };
}

// ---- Effectful functions ----

const messageOf = (error) => String(error?.message ?? error);

// Never throws: a non-zero exit, a signal, a failed start and an exceeded buffer all give ok: false.
function tool(file, args, { cwd, env }) {
  return new Promise((resolve) => {
    try {
      execFile(file, args, { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }, (error, stdout, stderr) => {
        resolve({ ok: error === null, stdout: stdout ?? '', stderr: stderr ?? '' });
      });
    } catch (error) {
      resolve({ ok: false, stdout: '', stderr: `${messageOf(error)}\n` });
    }
  });
}

function isExecutable(file) {
  try {
    accessSync(file, constants.X_OK);
    return true;
  } catch {
    return false;
  }
}

function findKeytool(env) {
  for (const dir of (env.PATH ?? '').split(':')) {
    if (dir === '') continue;
    const file = `${dir}/keytool`;
    try {
      if (statSync(file).isFile() && isExecutable(file)) return file;
    } catch {
      // not in this folder
    }
  }
  const file = `${env.JAVA_HOME || '/nonexistent'}/bin/keytool`;
  return isExecutable(file) ? file : null;
}

// One list of the run's commit through the contents API (post-build-signing M15); null for a missing release folder.
async function readList(name, optional, { env, fetch, out, token }) {
  const path = `app/signing-certificates/${name}/certificates.txt`;
  const sha = env.GITHUB_SHA;
  try {
    const response = await fetch(`${env.GITHUB_API_URL}/repos/${env.GITHUB_REPOSITORY}/contents/${path}?ref=${sha}`, {
      headers: {
        Accept: 'application/vnd.github.raw+json',
        Authorization: `Bearer ${token}`,
        'X-GitHub-Api-Version': '2022-11-28',
        'User-Agent': 'keltkey-sign-action',
      },
      signal: AbortSignal.timeout(30_000),
    });
    if (response.status === 200) {
      const text = Buffer.from(await response.arrayBuffer()).toString('utf8');
      out.stdout(`Read ${path} at ${sha}.\n`);
      return { ok: true, text };
    }
    if (response.status === 404 && optional) {
      out.stdout(`No folder app/signing-certificates/${name} at ${sha}.\n`);
      return { ok: true, text: null };
    }
    let detail = `HTTP ${response.status}`;
    const body = await response.text();
    try {
      const { message } = JSON.parse(body);
      if (typeof message === 'string') detail += `: ${message}`;
    } catch {
      // not JSON: the status alone
    }
    out.stdout(command('error', `Could not read ${path} at ${sha}: ${detail}`));
  } catch (error) {
    const cause = error?.cause === undefined ? '' : ` (${messageOf(error.cause)})`;
    out.stdout(command('error', `Could not read ${path} at ${sha}: ${messageOf(error)}${cause}`));
  }
  return { ok: false, text: null };
}

async function phases(env, fetch, out) {
  const input = (name) => env[`INPUT_${name}`];
  const error = (message) => (out.stdout(command('error', message)), 1);

  // Inputs and the runner's variables; the workflow always satisfies these.
  for (const name of RUNNER_VARIABLES) {
    if (isBlank(env[name])) return error(`The runner did not set ${name}.`);
  }
  const variant = input('VARIANT');
  if (variant !== 'logging' && variant !== 'nolog') {
    return error(`The input VARIANT is ${variant ?? ''}, not logging or nolog.`);
  }
  const buildTools = input('BUILD_TOOLS') ?? '';
  if (!isAbsolute(buildTools)) return error('The input BUILD_TOOLS is not an absolute path.');
  const token = input('TOKEN');
  if (isBlank(token)) return error('The input TOKEN is empty.');

  // A pull request run without the secrets leaves its APK unsigned; any other run needs all four
  // (post-build-signing M16). Only the names of blank secrets are printed, never a value.
  const secrets = Object.fromEntries(SECRET_NAMES.map((name) => [name, input(name)]));
  const decision = secretsDecision(secrets, env.GITHUB_EVENT_NAME);
  if (decision.kind !== null) out.stdout(command(decision.kind, decision.message));
  if (decision.skip) {
    appendFileSync(env.GITHUB_OUTPUT, 'signed=false\n');
    return 0;
  }
  if (decision.missing.length > 0) return 1;

  // The tools are not installed by the job; image contents change, so a missing one fails here (post-build-signing
  // M15).
  for (const name of ['apksigner', 'zipalign', 'aapt2']) {
    if (!isExecutable(`${buildTools}/${name}`)) return error(`${buildTools}/${name} is missing on this runner image.`);
  }
  const keytool = findKeytool(env);
  if (keytool === null) {
    return error('keytool is missing on this runner image (neither on PATH nor in $JAVA_HOME/bin).');
  }
  const applicationId = input('APPLICATION_ID') ?? '';
  // APPLICATION_ID goes into a URL and file names.
  if (!isAppId(applicationId)) return error('APPLICATION_ID is not an app id.');

  // Both lists of APPLICATION_ID at the run's commit; a missing release folder is reported, not an error
  // (post-build-signing M15).
  const id = `${applicationId}.dev`;
  const context = { env, fetch, out, token };
  const devList = await readList(id, false, context);
  if (!devList.ok) return 1;
  const releaseList = await readList(applicationId, true, context);
  if (!releaseList.ok) return 1;

  // The dev keystore, readable only by its owner (post-build-signing M15).
  const keystore = join(env.RUNNER_TEMP, KEYSTORE);
  const buffer = decodeBase64(secrets.KELTKEY_DEV_KEYSTORE_BASE64);
  if (buffer === null) return error('KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64.');
  writeFileSync(keystore, buffer, { mode: 0o600 });
  chmodSync(keystore, 0o600);
  out.stdout('Dev keystore decoded.\n');

  return signPhase({ env, out, buildTools, keytool, keystore, applicationId, variant, secrets,
    devText: devList.text, releaseText: releaseList.text });
}

// The checks of post-build-signing M15 in order; the job summary and the fingerprint's log line are written also when
// one fails, and a failure deletes the signed APK, so nothing is uploaded.
async function signPhase({ env, out, buildTools, keytool, keystore, applicationId, variant, secrets, devText,
  releaseText }) {
  const workspace = env.GITHUB_WORKSPACE;
  const id = `${applicationId}.dev`;
  const input = `${id}-${variant}-unsigned.apk`;
  const output = `signed/${id}-${variant}.apk`;
  const devList = `app/signing-certificates/${id}/certificates.txt`;
  const release = releaseRow(releaseText);
  const developer = developerRow(env.INPUT_DEVELOPER_NAME, env.INPUT_DEVELOPER_EMAIL);
  let fingerprint = null;
  let cn = '—';
  let onList = '—';
  let signedWith = '';
  let reason = '';
  let passed = false;

  const run = (name, args, extra) => tool(name === 'keytool' ? keytool : `${buildTools}/${name}`, args,
    { cwd: workspace, env: childEnv(env, extra) });
  const fail = (message) => {
    reason = message;
    out.stdout(command('error', message));
    return false;
  };
  const storePassword = { KELTKEY_DEV_KEYSTORE_PASSWORD: secrets.KELTKEY_DEV_KEYSTORE_PASSWORD };

  const checks = async () => {
    // 1. The artifact holds exactly the developer build of APPLICATION_ID.
    let files = [];
    try {
      files = readdirSync(join(workspace, 'unsigned')).filter((name) => !name.startsWith('.'));
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
    }
    if (files.length !== 1 || files[0] !== input) return fail(`The artifact does not hold exactly ${input}.`);
    const aapt2 = await run('aapt2', ['dump', 'packagename', `unsigned/${input}`]);
    out.stdout(aapt2.stderr);
    if (!aapt2.ok) {
      out.stdout(command('error', `aapt2 could not read unsigned/${input}.`));
      return false;
    }
    const pkg = aapt2.stdout.split('\n')[0];
    if (pkg !== id) return fail(`${input}'s package is ${pkg}, not ${id}.`);

    // 2. The keystore's certificate must be on the dev list before anything is signed. keytool's output is never
    // printed.
    const listing = await run('keytool', ['-list', '-v', '-keystore', keystore, '-alias',
      secrets.KELTKEY_DEV_KEY_ALIAS, '-storepass:env', 'KELTKEY_DEV_KEYSTORE_PASSWORD'], storePassword);
    if (!listing.ok) return fail('keytool could not read the dev keystore.');
    fingerprint = keytoolFingerprint(`${listing.stdout}\n${listing.stderr}`);
    if (fingerprint === null) return fail('keytool printed no SHA-256 fingerprint for the dev keystore.');
    if (!listLines(devText).includes(fingerprint)) {
      onList = 'no';
      return fail(`${id} would be signed with ${fingerprint}, which is not on ${devList}; add the fingerprint there `
        + '(with its proof) or use the right key.');
    }
    onList = 'yes';

    // 3. Alignment of the input.
    const alignedInput = await run('zipalign', ['-c', '-P', '16', '-v', '4', `unsigned/${input}`]);
    out.stdout(alignedInput.stderr);
    if (!alignedInput.ok) return fail(`${input} is not aligned for 16 KB pages (zipalign -c -P 16 -v 4).`);

    // 4. Sign (post-build-signing T15).
    mkdirSync(join(workspace, 'signed'), { recursive: true });
    const sign = await run('apksigner', ['sign', '--ks', keystore, '--ks-key-alias', secrets.KELTKEY_DEV_KEY_ALIAS,
      '--ks-pass', 'env:KELTKEY_DEV_KEYSTORE_PASSWORD', '--key-pass', 'env:KELTKEY_DEV_KEY_PASSWORD',
      '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
      '--v4-signing-enabled', 'false', '--alignment-preserved', '--out', output, `unsigned/${input}`],
    { ...storePassword, KELTKEY_DEV_KEY_PASSWORD: secrets.KELTKEY_DEV_KEY_PASSWORD });
    out.stdout(sign.stdout + sign.stderr);
    if (!sign.ok) return fail(`apksigner could not sign ${input}.`);
    signedWith = 'dev keystore';

    // 5. Exactly one signer, the keystore's, with exactly one DN.
    const verify = await run('apksigner', ['verify', '--print-certs', output]);
    if (!verify.ok) {
      out.stdout(verify.stdout + verify.stderr);
      return fail(`apksigner could not verify ${output}.`);
    }
    const { digests, dns } = signerCerts(`${verify.stdout}\n${verify.stderr}`);
    if (digests.length !== 1) return fail(`${output} has ${digests.length} signing certificates; expected one.`);
    if (playFormat(digests[0]) !== fingerprint) {
      return fail(`${output} is not signed with the dev keystore's certificate.`);
    }
    if (dns.length !== 1) return fail(`Expected one signing certificate DN in ${output}.`);
    cn = cnCell(dns[0]);

    // 6. Alignment of the output.
    const alignedOutput = await run('zipalign', ['-c', '-P', '16', '-v', '4', output]);
    out.stdout(alignedOutput.stderr);
    if (!alignedOutput.ok) return fail(`${output} is not aligned for 16 KB pages (zipalign -c -P 16 -v 4).`);

    // 7. What the signed build will show.
    if (developer.unset.length > 0) {
      out.stdout(command('warning', `The APK is signed with the dev keystore, but ${developer.unset.join(', ')} is not `
        + 'set; its privacy policy names no developer.'));
    }
    if (release.startsWith('empty')) {
      out.stdout(command('notice', 'The release list is empty; release builds show the stub.'));
    }
    out.stdout(`Signed ${output}.\n`);
    return true;
  };

  try {
    passed = await checks();
  } catch (error) {
    out.stdout(command('error', `The sign action failed: ${messageOf(error)}`));
    out.stderr(`${error?.stack ?? error}\n`);
  } finally {
    if (!passed) rmSync(join(workspace, 'signed'), { recursive: true, force: true });
    appendFileSync(env.GITHUB_STEP_SUMMARY, renderSummary({ file: basename(output), cn, fingerprint,
      signedWith: signedWith || `— (not signed: ${reason || 'the job failed'})`, onList, devList, release,
      developer: developer.cell }));
    if (fingerprint !== null) out.stdout(`Signing certificate SHA-256 (Play Console format): ${fingerprint}\n`);
  }
  if (!passed) return 1;
  appendFileSync(env.GITHUB_OUTPUT, 'signed=true\n');
  return 0;
}

// The main step. Returns 0 or 1 and never throws.
export async function run({ env, fetch, out = defaultOut }) {
  try {
    return await phases(env, fetch, out);
  } catch (error) {
    out.stdout(command('error', `The sign action failed: ${messageOf(error)}`));
    out.stderr(`${error?.stack ?? error}\n`);
    return 1;
  }
}

// The post step: removes the keystore, also after a failure or a cancellation (sign-javascript-action M6).
export function post({ env, out = defaultOut }) {
  if (isBlank(env.RUNNER_TEMP)) {
    out.stdout(command('error', 'The runner did not set RUNNER_TEMP.'));
    return 1;
  }
  const keystore = join(env.RUNNER_TEMP, KEYSTORE);
  try {
    if (!existsSync(keystore)) {
      out.stdout('No dev keystore to remove.\n');
      return 0;
    }
    rmSync(keystore, { force: true });
    out.stdout('Dev keystore removed.\n');
    return 0;
  } catch (error) {
    out.stdout(command('error', `Could not remove the dev keystore: ${messageOf(error)}`));
    return 1;
  }
}

// The two marks of the main step's start, so that its post step never signs.
export function markStart({ env, out = defaultOut }) {
  let ok = true;
  const mark = (variable, write) => {
    try {
      if (isBlank(env[variable])) {
        out.stdout(command('error', `The runner did not set ${variable}.`));
        ok = false;
      } else {
        write(env[variable]);
      }
    } catch (error) {
      out.stdout(command('error', `The sign action could not mark its start: ${messageOf(error)}`));
      ok = false;
    }
  };
  mark('RUNNER_TEMP', (dir) => writeFileSync(join(dir, STARTED), '', { flag: 'wx', mode: 0o600 }));
  mark('GITHUB_STATE', (file) => appendFileSync(file, 'isPost=true\n'));
  return ok;
}

export function isPostStart(env) {
  return env.STATE_isPost === 'true' || (!isBlank(env.RUNNER_TEMP) && existsSync(join(env.RUNNER_TEMP, STARTED)));
}

async function main() {
  const env = process.env;
  if (isPostStart(env)) return post({ env, out: defaultOut });
  if (!markStart({ env, out: defaultOut })) return 1;
  return run({ env, fetch: globalThis.fetch, out: defaultOut });
}

// Only when Node.js started this file, so the tests can import it.
if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await main();
}

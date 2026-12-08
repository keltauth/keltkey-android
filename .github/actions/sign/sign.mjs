// The signing jobs' logic (spec sign-javascript-action): a JavaScript action of the repository (M1) on Node.js
// built-ins only (M2), running every tool with execFile and the passwords only in the tool's environment (M3). Each
// tool is found when it is first called; one that cannot be started is missing (M11). The certificates are read with
// crypto.X509Certificate (M14). This file is the main step; post.mjs is the post step, which only removes the keystore.
import { appendFileSync, existsSync, mkdirSync, readdirSync, realpathSync, rmSync, writeFileSync } from 'node:fs';
import { basename, join } from 'node:path';
import { execFile } from 'node:child_process';
import { X509Certificate } from 'node:crypto';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);

export const SECRET_NAMES = ['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_ALIAS',
  'KELTKEY_DEV_KEY_PASSWORD'];
const KEYSTORE = 'keltkey-dev.jks';
const defaultOut = { stdout: (text) => process.stdout.write(text), stderr: (text) => process.stderr.write(text) };

// ---- Pure functions ----

// The whitespace of String.prototype.trim() (sign-javascript-action M13).
export function isBlank(value) {
  return value === undefined || value.trim() === '';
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

// The lines of a list without comments and blank lines, trimmed as the build's parseCertificateList trims them, which
// checks every list in every build (sign-javascript-action M13).
export function listLines(text) {
  return text.split('\n').map((line) => line.trim()).filter((line) => line !== '' && !line.startsWith('#'));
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

// The PEM certificates in a tool's output, in order.
export function pemBlocks(text) {
  return text.match(/-----BEGIN CERTIFICATE-----[\s\S]*?-----END CERTIFICATE-----/g) ?? [];
}

// A value as a Markdown code span in a table cell: the fence is longer than any backtick run in it, | is escaped.
export function codeCell(value) {
  let fence = '`';
  while (value.includes(fence)) fence += '`';
  const span = fence.length === 1 ? fence + value + fence : `${fence} ${value} ${fence}`;
  return span.replaceAll('|', '\\|');
}

// cn is the CN of a certificate's toLegacyObject().subject: a string, an array of strings, or undefined.
export function cnCell(cn) {
  const values = [cn ?? []].flat();
  return values.length === 0 ? '— (the DN has no CN)' : values.map(codeCell).join(', ');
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
    if (!/^(INPUT|ACTIONS)_/.test(key)) result[key] = value;
  }
  return { ...result, ...extra };
}

// ---- Effectful functions ----

const messageOf = (error) => String(error?.message ?? error);

class MissingToolError extends Error {}

// A tool that cannot be started (ENOENT, EACCES) is missing on the runner image (sign-javascript-action M11). Any
// other failure (a non-zero exit, a signal, an exceeded buffer) gives ok: false with the tool's output.
async function call(file, args, { cwd, env }) {
  try {
    const { stdout, stderr } = await execFileAsync(file, args,
      { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    return { ok: true, stdout, stderr };
  } catch (error) {
    if (error.code === 'ENOENT' || error.code === 'EACCES') {
      throw new MissingToolError(file === 'keytool' ? 'keytool is missing on this runner image (not on PATH).'
        : `${file} is missing on this runner image.`);
    }
    return { ok: false,
      stdout: typeof error.stdout === 'string' ? error.stdout : '',
      stderr: typeof error.stderr === 'string' ? error.stderr : `${messageOf(error)}\n` };
  }
}

// One list of the run's commit through the contents API (post-build-signing M15); null for a missing release folder.
async function readList(name, optional, { env, fetch, out, token }) {
  const path = `app/signing-certificates/${name}/certificates.txt`;
  const sha = env.GITHUB_SHA;
  const failed = (detail) => {
    out.stdout(command('error', `Could not read ${path} at ${sha}: ${detail}`));
    return { ok: false };
  };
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
    if (response.status === 404 && optional) {
      out.stdout(`No folder app/signing-certificates/${name} at ${sha}.\n`);
      return { ok: true, text: null };
    }
    if (response.status !== 200) return failed(`HTTP ${response.status}`);
    const text = Buffer.from(await response.arrayBuffer()).toString('utf8');
    out.stdout(`Read ${path} at ${sha}.\n`);
    return { ok: true, text };
  } catch (error) {
    const cause = error?.cause === undefined ? '' : ` (${messageOf(error.cause)})`;
    return failed(`${messageOf(error)}${cause}`);
  }
}

// The checks of post-build-signing M15 in order. Returns true when all pass; a failed check sets row.reason and gives
// its error. A missing tool throws to run().
async function checks(row, { env, out, buildTools, keystore, secrets, id, input, output, devList, devText, release,
  developer }) {
  const workspace = env.GITHUB_WORKSPACE;
  // keytool is found on the PATH of the child environment, the build tools by their absolute path (M11).
  const tool = (name, args, extra) => call(name === 'keytool' ? 'keytool' : `${buildTools}/${name}`, args,
    { cwd: workspace, env: childEnv(env, extra) });
  const fail = (message) => {
    row.reason = message;
    out.stdout(command('error', message));
    return false;
  };
  const storePassword = { KELTKEY_DEV_KEYSTORE_PASSWORD: secrets.KELTKEY_DEV_KEYSTORE_PASSWORD };

  // 1. The artifact holds exactly the developer build of APPLICATION_ID.
  const dir = join(workspace, 'unsigned');
  const files = existsSync(dir) ? readdirSync(dir) : [];
  if (files.length !== 1 || files[0] !== input) return fail(`The artifact does not hold exactly ${input}.`);
  const aapt2 = await tool('aapt2', ['dump', 'packagename', `unsigned/${input}`]);
  out.stdout(aapt2.stderr);
  if (!aapt2.ok) {
    out.stdout(command('error', `aapt2 could not read unsigned/${input}.`));
    return false;
  }
  const pkg = aapt2.stdout.split('\n')[0];
  if (pkg !== id) return fail(`${input}'s package is ${pkg}, not ${id}.`);

  // 2. The keystore's certificate must be on the dev list before anything is signed. keytool's output is never
  // printed.
  const exported = await tool('keytool', ['-exportcert', '-rfc', '-keystore', keystore, '-alias',
    secrets.KELTKEY_DEV_KEY_ALIAS, '-storepass:env', 'KELTKEY_DEV_KEYSTORE_PASSWORD'], storePassword);
  if (!exported.ok) return fail('keytool could not read the dev keystore.');
  const [block] = pemBlocks(exported.stdout);
  if (block === undefined) return fail('keytool printed no certificate for the dev keystore.');
  row.fingerprint = new X509Certificate(block).fingerprint256;
  if (!listLines(devText).includes(row.fingerprint)) {
    row.onList = 'no';
    return fail(`${id} would be signed with ${row.fingerprint}, which is not on ${devList}; add the fingerprint there `
      + '(with its proof) or use the right key.');
  }
  row.onList = 'yes';

  // 3. Alignment of the input.
  const alignedInput = await tool('zipalign', ['-c', '-P', '16', '-v', '4', `unsigned/${input}`]);
  out.stdout(alignedInput.stderr);
  if (!alignedInput.ok) return fail(`${input} is not aligned for 16 KB pages (zipalign -c -P 16 -v 4).`);

  // 4. Sign (post-build-signing T15).
  mkdirSync(join(workspace, 'signed'), { recursive: true });
  const sign = await tool('apksigner', ['sign', '--ks', keystore, '--ks-key-alias', secrets.KELTKEY_DEV_KEY_ALIAS,
    '--ks-pass', 'env:KELTKEY_DEV_KEYSTORE_PASSWORD', '--key-pass', 'env:KELTKEY_DEV_KEY_PASSWORD',
    '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
    '--v4-signing-enabled', 'false', '--alignment-preserved', '--out', output, `unsigned/${input}`],
  { ...storePassword, KELTKEY_DEV_KEY_PASSWORD: secrets.KELTKEY_DEV_KEY_PASSWORD });
  out.stdout(sign.stdout + sign.stderr);
  if (!sign.ok) return fail(`apksigner could not sign ${input}.`);
  row.signedWith = 'dev keystore';

  // 5. Exactly one signing certificate, the keystore's; a certificate printed twice counts once.
  const verify = await tool('apksigner', ['verify', '--print-certs-pem', output]);
  if (!verify.ok) {
    out.stdout(verify.stdout + verify.stderr);
    return fail(`apksigner could not verify ${output}.`);
  }
  const signers = new Map(pemBlocks(verify.stdout).map((pem) => {
    const certificate = new X509Certificate(pem);
    return [certificate.fingerprint256, certificate];
  }));
  if (signers.size !== 1) return fail(`${output} has ${signers.size} signing certificates; expected one.`);
  const [[fingerprint, certificate]] = signers;
  if (fingerprint !== row.fingerprint) return fail(`${output} is not signed with the dev keystore's certificate.`);
  row.cn = cnCell(certificate.toLegacyObject().subject.CN);

  // 6. Alignment of the output.
  const alignedOutput = await tool('zipalign', ['-c', '-P', '16', '-v', '4', output]);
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
}

// The main step. Returns 0 or 1. Once the sign phase has started, the job summary and the fingerprint's log line are
// written also when it fails, after the failure's error, and a failure deletes the signed APK, so nothing is uploaded.
export async function run({ env, fetch, out = defaultOut }) {
  const input = (name) => env[`INPUT_${name}`];
  const error = (message) => (out.stdout(command('error', message)), 1);
  let row = null;
  let summary = null;
  try {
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

    // The tools are not checked here: each is found when the sign phase first calls it (sign-javascript-action M11).
    const applicationId = input('APPLICATION_ID') ?? '';
    // APPLICATION_ID goes into a URL and file names.
    if (!isAppId(applicationId)) return error('APPLICATION_ID is not an app id.');

    // Both lists of APPLICATION_ID at the run's commit; a missing release folder is reported, not an error
    // (post-build-signing M15).
    const listId = `${applicationId}.dev`;
    const lists = { env, fetch, out, token: input('TOKEN') };
    const dev = await readList(listId, false, lists);
    if (!dev.ok) return 1;
    const releaseList = await readList(applicationId, true, lists);
    if (!releaseList.ok) return 1;

    // The dev keystore, a new file readable only by its owner (post-build-signing M15).
    const keystore = join(env.RUNNER_TEMP, KEYSTORE);
    const buffer = decodeBase64(secrets.KELTKEY_DEV_KEYSTORE_BASE64);
    if (buffer === null) return error('KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64.');
    writeFileSync(keystore, buffer, { flag: 'wx', mode: 0o600 });
    out.stdout('Dev keystore decoded.\n');

    // The sign phase (post-build-signing M15): from here on the summary is written.
    // insecure-build T16: the insecure build's package is ‹APPLICATION_ID›.dev.insecure, always with logging; its
    // signer is checked against the dev build's list.
    const variant = input('VARIANT');
    const id = variant === 'insecure' ? `${listId}.insecure` : listId;
    const shape = variant === 'insecure' ? 'logging' : variant;
    const output = `signed/${id}-${shape}.apk`;
    const devList = `app/signing-certificates/${listId}/certificates.txt`;
    const release = releaseRow(releaseList.text);
    const developer = developerRow(input('DEVELOPER_NAME'), input('DEVELOPER_EMAIL'));
    summary = { output, devList, release, developer };
    row = { fingerprint: null, cn: '—', onList: '—', signedWith: '', reason: '', passed: false };
    row.passed = await checks(row, { env, out, buildTools: input('BUILD_TOOLS'), keystore, secrets, id,
      input: `${id}-${shape}-unsigned.apk`, output, devList, devText: dev.text, release, developer });
    if (!row.passed) return 1;
    appendFileSync(env.GITHUB_OUTPUT, 'signed=true\n');
    return 0;
  } catch (thrown) {
    if (thrown instanceof MissingToolError) {
      out.stdout(command('error', thrown.message));
    } else {
      out.stdout(command('error', `The sign action failed: ${messageOf(thrown)}`));
      out.stderr(`${thrown?.stack ?? thrown}\n`);
    }
    return 1;
  } finally {
    if (row !== null) {
      const { output, devList, release, developer } = summary;
      if (!row.passed) rmSync(join(env.GITHUB_WORKSPACE, 'signed'), { recursive: true, force: true });
      appendFileSync(env.GITHUB_STEP_SUMMARY, renderSummary({ file: basename(output), cn: row.cn,
        fingerprint: row.fingerprint, signedWith: row.signedWith || `— (not signed: ${row.reason || 'the job failed'})`,
        onList: row.onList, devList, release, developer: developer.cell }));
      if (row.fingerprint !== null) {
        out.stdout(`Signing certificate SHA-256 (Play Console format): ${row.fingerprint}\n`);
      }
    }
  }
}

// Only when Node.js started this file, so the tests can import it.
if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await run({ env: process.env, fetch: globalThis.fetch });
}

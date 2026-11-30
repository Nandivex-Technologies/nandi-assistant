#!/usr/bin/env node
// Owner tool for Nandi activation codes. Runs on the owner's computer, never inside the app.
//
//   node codes.mjs create [count] [note]   make one or more codes
//   node codes.mjs list                     show every code and the phone that used it
//   node codes.mjs remove <code>            delete a code and the phone that used it (that phone is blocked)
//
// Credentials: a Firebase service account key, saved as service-account.json next to this file
// (or point GOOGLE_APPLICATION_CREDENTIALS at it). Keep that file private. It is ignored by git.

import { existsSync, readFileSync } from 'node:fs';
import { randomInt } from 'node:crypto';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { initializeApp, cert } from 'firebase-admin/app';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';

// Same alphabet as the app: no 0, O, 1, I, L.
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
const LENGTH = 8;

const here = dirname(fileURLToPath(import.meta.url));
const keyPath = process.env.GOOGLE_APPLICATION_CREDENTIALS || join(here, 'service-account.json');

if (!existsSync(keyPath)) {
  console.error(`No service account key found at ${keyPath}.`);
  console.error('Firebase console, Project settings, Service accounts, Generate new private key. Save it as service-account.json here.');
  process.exit(1);
}

const db = (() => {
  const key = JSON.parse(readFileSync(keyPath, 'utf8'));
  initializeApp({ credential: cert(key) });
  return getFirestore();
})();

const generate = () => Array.from({ length: LENGTH }, () => ALPHABET[randomInt(ALPHABET.length)]).join('');
const show = (code) => `NANDI-${code.slice(0, 4)}-${code.slice(4)}`;

function normalise(typed) {
  let letters = typed.toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (letters.startsWith('NANDI') && letters.length === 5 + LENGTH) letters = letters.slice(5);
  return letters.length === LENGTH && [...letters].every((c) => ALPHABET.includes(c)) ? letters : null;
}

const when = (timestamp) => (timestamp ? timestamp.toDate().toLocaleString() : '-');

async function create(count, note) {
  for (let i = 0; i < count; i++) {
    let code;
    // A clash is very unlikely, but create() fails on an existing id, so just try another one.
    for (;;) {
      code = generate();
      try {
        await db.collection('codes').doc(code).create({ note, createdAt: FieldValue.serverTimestamp(), usedBy: null });
        break;
      } catch (e) {
        if (e.code !== 6) throw e; // 6 is ALREADY_EXISTS
      }
    }
    console.log(show(code) + (note ? `   (${note})` : ''));
  }
}

async function list() {
  const [codes, devices] = await Promise.all([db.collection('codes').orderBy('createdAt', 'desc').get(), db.collection('devices').get()]);
  const byId = new Map(devices.docs.map((d) => [d.id, d.data()]));
  if (codes.empty) return console.log('No codes yet.');
  for (const doc of codes.docs) {
    const c = doc.data();
    const device = c.usedBy ? byId.get(c.usedBy) : null;
    const status = c.usedBy
      ? `used on ${device?.model ?? 'a phone'}, last seen ${when(device?.lastSeen)}`
      : 'not used yet';
    console.log(`${show(doc.id)}  ${status}${c.note ? `  (${c.note})` : ''}`);
  }
}

async function remove(typed) {
  const code = normalise(typed ?? '');
  if (!code) return fail('That does not look like a code.');
  const ref = db.collection('codes').doc(code);
  const snap = await ref.get();
  if (!snap.exists) return fail('No such code.');
  const batch = db.batch();
  const usedBy = snap.data().usedBy;
  if (usedBy) batch.delete(db.collection('devices').doc(usedBy));
  batch.delete(ref);
  await batch.commit();
  console.log(usedBy ? 'Removed the code and the phone that used it. That phone stops at its next check.' : 'Deleted the code.');
}

function fail(message) {
  console.error(message);
  process.exitCode = 1;
}

const [command, ...args] = process.argv.slice(2);
try {
  if (command === 'create') {
    const count = Number.parseInt(args[0], 10);
    const hasCount = Number.isInteger(count) && count > 0;
    await create(hasCount ? Math.min(count, 100) : 1, (hasCount ? args.slice(1) : args).join(' ').trim().slice(0, 60));
  } else if (command === 'list') {
    await list();
  } else if (command === 'remove') {
    await remove(args.join(' '));
  } else {
    console.log('Usage:\n  node codes.mjs create [count] [note]\n  node codes.mjs list\n  node codes.mjs remove <code>');
  }
} catch (e) {
  fail(`Failed: ${e.message}`);
}

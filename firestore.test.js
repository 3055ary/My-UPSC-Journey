import { readFileSync } from 'node:fs';
import { test, before, after } from 'node:test';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, updateDoc, deleteDoc, collection, getDocs, serverTimestamp } from 'firebase/firestore';

const DB_ID = 'ai-studio-android-myupscjo-24a35e15-43cf-49dc-b001-edc66868dcf6';
let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'my-upsc-journey-rules-test',
    firestore: {
      databaseId: DB_ID,
      rules: readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085
    }
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test('unauthenticated users cannot read or write any user or pyq collection', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DB_ID);
  await assertFails(getDoc(doc(unauthDb, 'users', 'userA')));
  await assertFails(getDocs(collection(unauthDb, 'mains_pyqs')));
  await assertFails(setDoc(doc(unauthDb, 'users/userA/mains_evaluations', 'e1'), { id: 'e1' }));
});

test('owner can create/read/delete own profile & evaluation, but cannot spoof quota limit or read another user', async () => {
  const userADb = testEnv.authenticatedContext('userA', { email: 'a@example.com', email_verified: true }).firestore(DB_ID);
  const userBDb = testEnv.authenticatedContext('userB', { email: 'b@example.com', email_verified: true }).firestore(DB_ID);

  await assertSucceeds(setDoc(doc(userADb, 'users', 'userA'), {
    uid: 'userA',
    displayName: 'Aspirant A',
    dailyAiLimit: 30,
    dailyAiUsedCount: 1,
    dailyUsageDate: '2026-12-14',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  // Cannot escalate dailyAiLimit on update
  await assertFails(updateDoc(doc(userADb, 'users', 'userA'), { dailyAiLimit: 999 }));

  // Owner can create valid evaluation
  await assertSucceeds(setDoc(doc(userADb, 'users/userA/mains_evaluations', 'eval1'), {
    id: 'eval1',
    userId: 'userA',
    paperType: 'GS2',
    questionText: 'Discuss federalism in India.',
    maxMarks: 15,
    wordLimit: 250,
    language: 'EN',
    scoreOutOf100: 62.5,
    scaledMarks: 9.4,
    workStatus: 'COMPLETED',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  // Reject out-of-range score > 100
  await assertFails(setDoc(doc(userADb, 'users/userA/mains_evaluations', 'evalBad'), {
    id: 'evalBad',
    userId: 'userA',
    paperType: 'GS2',
    questionText: 'Invalid',
    maxMarks: 15,
    wordLimit: 250,
    language: 'EN',
    scoreOutOf100: 120,
    scaledMarks: 18,
    workStatus: 'COMPLETED',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  // Cross-user isolation
  await assertFails(getDoc(doc(userBDb, 'users', 'userA')));
  await assertFails(getDoc(doc(userBDb, 'users/userA/mains_evaluations', 'eval1')));
  await assertFails(deleteDoc(doc(userBDb, 'users/userA/mains_evaluations', 'eval1')));
  await assertFails(getDocs(collection(userBDb, 'users')));

  // Owner delete works
  await assertSucceeds(deleteDoc(doc(userADb, 'users/userA/mains_evaluations', 'eval1')));
});

test('mains_pyqs allows signed-in reads and admin-only writes; admins collection is read-only', async () => {
  const regularDb = testEnv.authenticatedContext('userA', { email: 'student@example.com', email_verified: true }).firestore(DB_ID);
  const adminDb = testEnv.authenticatedContext('adminUid', { email: 'vairuajaykumar@gmail.com', email_verified: true }).firestore(DB_ID);

  // Regular user cannot self-promote to admin or write mains_pyqs
  await assertFails(setDoc(doc(regularDb, 'admins', 'userA'), { role: 'admin' }));
  await assertFails(setDoc(doc(regularDb, 'mains_pyqs', 'p1'), {
    id: 'p1', year: 2024, paperType: 'GS2', topic: 'Polity',
    questionText: 'Test', maxMarks: 15, wordLimit: 250, source: 'UPSC',
    createdAt: serverTimestamp(), updatedAt: serverTimestamp()
  }));

  // Admin can write mains_pyqs; signed-in user can read
  await assertSucceeds(setDoc(doc(adminDb, 'mains_pyqs', 'p1'), {
    id: 'p1', year: 2024, paperType: 'GS2', topic: 'Polity',
    questionText: 'Examine the role of Finance Commission.', maxMarks: 15, wordLimit: 250, source: 'UPSC CSE Mains 2024',
    createdAt: serverTimestamp(), updatedAt: serverTimestamp()
  }));
  await assertSucceeds(getDoc(doc(regularDb, 'mains_pyqs', 'p1')));
});

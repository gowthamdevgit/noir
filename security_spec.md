# NOIR Security Specification (`security_spec.md`)

## 1. Data Invariants
1. **Strict Account Isolation**: Every document under `users/{uid}` and all nested subcollections belongs exclusively to `uid`. Cross-account reads, lists, creates, updates, and deletes must fail.
2. **Email Verification Gate on Writes**: Standard write operations require `request.auth.token.email_verified == true`. Google Sign-In satisfies this automatically; unverified Email/Password users cannot write until verified.
3. **Immutable Ownership & Creation Time**: `uid`, `profileId`, `createdAt`, `addedAt`, and `backupId` cannot change after creation.
4. **Server Timestamp Integrity**: `createdAt`, `updatedAt`, `lastLoginAt`, and `lastWatchedAt` must equal `request.time` on create/update as applicable.
5. **No Client Role / Admin Escalation**: `users/{uid}` forbids `role`, `isAdmin`, `admin`, and `permissions` fields. Admin privileges come exclusively from existence of `/admins/{request.auth.uid}` (which denies all client writes).
6. **Zero Stream URL / Secret Leakage**: `audioMappings` forbids `streamUrl`, `url`, `signedUrl`, `headers`, or `token` fields. `addons` forbids `apiKey`, `accessToken`, `secret`, or `headers`.
7. **Master Gate Relational Integrity**: Subcollection writes verify parent documents (`users/{uid}`, `profiles/{profileId}`, `backups/{backupId}`) exist.
8. **Bounded Payloads & ID Poisoning Protection**: Document IDs must match `^[a-zA-Z0-9_\-]+$` (<= 128 chars). Every string and array enforces explicit max size bounds; backup chunks hold at most 50 items.
9. **Read-Only Public Configuration**: `publicAddons` and `appConfig` are read-only for regular users and writable only by verified admins.

## 2. The "Dirty Dozen" Attack Payloads
1. **Identity Spoofing on User Create**: Write `/users/alice` with `{ uid: "bob", ... }` while signed in as `alice` -> DENIED.
2. **Self-Assigned Admin Privilege**: Write `/users/alice` with `{ isAdmin: true, role: "admin" }` -> DENIED (`hasOnly` shadow field check).
3. **Cross-Account Subcollection Read**: Read `/users/bob/profiles/default/favorites/tt1234` as `alice` -> DENIED.
4. **Unverified Email Write**: Write `/users/alice/addons/stremio-1` with `email_verified: false` -> DENIED.
5. **Ghost / Shadow Field Injection**: Update `/users/alice/profiles/p1` with `{ isVerified: true }` -> DENIED.
6. **ID Poisoning**: Create `/users/alice/profiles/` with doc ID of 200 chars or containing spaces/`$` -> DENIED (`isValidId`).
7. **Timestamp Forgery**: Create `/users/alice/profiles/p1/continueWatching/tt1` with `updatedAt: "2099-01-01T00:00:00Z"` -> DENIED (`request.time`).
8. **Stream URL / Secret Leak in Audio Mapping**: Create `audioMappings/m1` containing `streamUrl: "https://signed.example.com/tok"` -> DENIED (`hasOnly`).
9. **Admin Collection Escalation**: Create `/admins/alice` as `alice` -> DENIED (`allow write: if false`).
10. **Public Config Tampering**: Update `/appConfig/maintenance` as non-admin user -> DENIED.
11. **Oversized Backup Chunk**: Create `backups/b1/chunks/c0` with `items` length 51 -> DENIED (`items.size() <= 50`).
12. **Immutable Ownership Tamper**: Update `continueWatching/tt1` changing `profileId` or `createdAt` / `uid` -> DENIED.

## 3. Emulator Verification Plan
Run against Firebase Emulator Suite (`firebase emulators:start --only firestore,auth`) using `@firebase/rules-unit-testing` to verify all 12 payloads return `PERMISSION_DENIED` while legitimate owner operations succeed.

# Account and cloud backup contract

The Android client uses Supabase Auth and the existing lastpay_api.user_save view / lastpay_api.save_game RPC. Production schema, policies, Auth settings and existing users are not changed by this update.

## Identity and authentication

The owner is the verified Supabase User ID, never an email. Different users may have the same password. A failed password login intentionally does not prove whether an address exists. Signup without a session requires confirmation and can be an obfuscated response for an existing user. The client must not promise a new account or delivery of an email.

Access and refresh tokens are AES-GCM encrypted with an Android Keystore key in noBackupFilesDir. Passwords are not persisted. Refresh is serialized. Temporary network failures retain the session; a definitively invalid refresh requires a new sign-in. Logout clears Auth only, without modifying Room. Password recovery requests use the existing server email flow; email delivery and the configured destination require a separate live check.

Every cloud HTTP request carries a local expected owner. Before sending, the interceptor compares it with the token subject and strips the internal owner header. This prevents a concurrent account switch from uploading A's reviewed snapshot under B's token. It is not a substitute for JWT verification and RLS on the server.

## Storage and conflicts

The existing server table has a primary/foreign key user_id referencing auth.users(id), a JSONB snapshot, revision and server updated_at. SELECT is restricted to the permanent authenticated owner, including through the security-invoker view. Direct client INSERT/UPDATE is not granted. The RPC derives the owner from auth.uid(), serializes writes and checks expectedRevision. The JSONB limit is 262144 bytes. No additional table or production migration is required for this client format.

The last_paycheck_android namespace preserves unrelated pre-existing account JSON. Its versioned gzip/base64 envelope holds a checksum and the existing complete GameSession serialization, financial journal, operation receipts and device promo claims. No financial model is duplicated. New envelopes retain a copy creation timestamp from the device, explicitly labelled in the UI. Older envelopes have an unknown creation date. Server updated_at and revision remain authoritative for conflict checks; the device timestamp never selects a winner.

Signing in never replaces a local game. The account screen retrieves metadata, compares local/cloud character, day, level, cash and revisions, and requires explicit confirmation. Upload permits a verified continuation of the cloud history, not a silently diverged replacement. Changing either snapshot or owner invalidates the review. An uncertain/lost write response does not trigger an automatic POST replay: refresh the server revision first.

Explicit restore may roll back a local game or replace a different game. Before mutation the complete local bundle is atomically written and read back with checksum validation in the app-private no_backup/before-cloud-restore recovery archive. Room then atomically replaces snapshot/journal/receipts, retains device promo claims, and opens the game paused. Restore also advances the local revision beyond both snapshots, so an older running coordinator cannot overwrite the restored game. A failure leaves the old Room transaction intact. The ordinary previous-checkpoint slot is retained only when its journal is a prefix of the restored history; a divergent branch is recoverable from the complete archive, not from an incomplete snapshot-only slot. The recovery archive is private recovery storage, not a public export; it is not automatically sent to a different account.

## Trust boundary

This is an offline game with optional manual backups, not an authoritative server economy. Restoring an old copy can restore previously spent local money and local reward eligibility. A checksum detects accidental damage; an altered client can recompute it. Balances are never arithmetically merged. Restored receipts block replay of operations present in that copy, and existing device promo claims are retained. The current backend has no authoritative promo/reward ledger: cross-device one-time rewards are not guaranteed against rollback. Such a feature would require a separately designed server transaction ledger and approved deployment. RLS protects account separation, not the truth of financial values submitted by an offline client.

## Verification

Run domain/data/presentation unit tests, Android Lint and ktlint. Native Room restore tests use isolated databases. server/supabase/tests/cloud-save-isolation.mjs applies the exact existing migrations to a fresh in-memory PostgreSQL engine (PGlite), then checks A/B isolation, denied direct writes, CAS/retry and size constraints. Install PGlite outside the checkout, set PGLITE_MODULE to its dist/index.js entry point, then run that script with Node. Its Auth claims are fixtures: it does not test GoTrue, email or hosted Supabase.

Complete live acceptance requires an authorized test Supabase project: register and confirm A/B (the same password is allowed), sign in on two QA installations, play/save A, verify server acknowledgement, restore A on the second installation and compare the entire bundle, continue and upload a new revision, test stale CAS, then verify B cannot select or alter A. Never use a service-role key in Android or modify the Honor save for this procedure. Without that environment, local results must not be reported as a successful hosted cloud round trip.

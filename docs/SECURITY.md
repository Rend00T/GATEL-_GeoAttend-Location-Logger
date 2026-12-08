# Local security and privacy

Registration creates only worker accounts. Passwords retain their exact UTF-8 input, use a random 16-byte salt and PBKDF2-HMAC-SHA256 with 600,000 iterations, and are stored as a 32-byte derived value plus its parameters. The implementation uses the platform HMAC primitive for API 24 compatibility; a standard known-vector test verifies the derivation. Verification compares bytes with MessageDigest.isEqual. Invalid logins wait at least one second before another attempt in the same process.

Only the debug source set seeds the two documented demonstration accounts. They use the same hashing and login path as any account. The release source set inserts no demo account. For a non-demo deployment, deliver a separately authorized provisioning build or installer step that hashes a unique administrator password and inserts an admin through a controlled local flow. The current public registration screen cannot provision administrators.

A stored user ID is rechecked against SQLite on restoration. With remember-me disabled, authentication lasts for the current app process. Logout clears the saved session, pauses running simulation, and clears route history. A remembered identifier may remain without granting access. The Activity validates role-specific destinations and the repository constrains mutations by role, owner, and active attendance. SharedPreferences stores lightweight settings and session IDs. Ambiguous legacy records stay quarantined in the original private preferences, and the legacy plaintext credential is scrubbed after processing.

The manifest disables backup requests and keeps MainActivity non-exported. Document URIs require Android's picker and a granted permission. CSV exports contain attendance data only and require an explicit destination. Location evidence is marked REAL or DEMO, with independent camera and face detection provenance. Phase 3 requests only foreground location permissions. The standard CSV omits coordinates. Device-reported mock locations are rejected, with no claim of spoof-proof verification.

This same-device prototype depends on Android app isolation and a trustworthy device clock. A rooted device, compromised app process or tampered database falls outside its protection. Retry delay is process-local. There is no remote identity verification, encryption-at-rest beyond platform storage protection, or production admin onboarding.

## Phase 4

Phase 4 uses optional framework sensors without adding sensor permissions. Monitoring stops on pause. Evidence is scoped to the authenticated attendance attempt and readable only through authorized attendance queries.

## Phase 5 photo privacy

Capture requires explicit user action. ML Kit processes the JPEG locally and reports face count. Attendance selfie's private storage is excluded from public sharing and CSV. Workers can read only owned records, while a validated same-device admin can inspect local records. No identity template or liveness result is generated. Printed images or replay can satisfy a face count. Release rejects demo components on the attendance write path. Incomplete historical demo sessions remain readable and can be completed via the debug workflow.

## Local deployment trust

The device custodian authorizes the initial setup and sets an administrator credential. Eligibility is checked inside a write transaction using the fresh deployment marker and absence of accounts. Worker registration still writes the worker role. Existing deployments do not reopen setup if admin access is lost. See [release guide](RELEASE_GUIDE.md).

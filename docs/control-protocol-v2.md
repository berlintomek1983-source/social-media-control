# Social Media Control 2.0

The Android client is a control surface; an independent worker executes durable jobs. ChatGPT integration must use an authenticated HTTPS service, not an embedded privileged key.

## Job contract
POST /v1/jobs: idempotency_key, platform, operation, media_reference, metadata, visibility (private by default), approval_reference for public publishing. Return job_id and state. GET /v1/jobs/{id}: state, timestamps, sanitized error, platform result ID. POST /v1/jobs/{id}/cancel: cancel only before irreversible execution.

States: queued, running, awaiting_auth, awaiting_approval, succeeded, failed, uncertain, cancelled. Uncertain uploads must be reconciled before retry. Never blindly retry publishing.

## Security and operations
Use scoped OAuth credentials, encrypted server-side storage, authenticated requests, per-account authorization, audit logs, explicit spend cap of zero by default. Never put service-role keys in Android or source control. Use official platform APIs first; browser automation only where permitted, with human intervention for MFA. No public release without applicable authorization. Existing Instagram worker must be audited before migration.

## Acceptance gates
1. Authenticated job submission and status retrieval on deployed service.
2. Restart-safe durable queue and duplicate protection.
3. Private YouTube upload and verification; related video only if supported.
4. Instagram and TikTok authorization and platform-specific publishing tests.
5. Android integration and successful APK build.
6. ChatGPT plugin integration against deployed HTTPS endpoint.

This document is a design contract, not an implemented or deployed service.

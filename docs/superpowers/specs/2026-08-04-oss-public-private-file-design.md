# OSS Public/Private File Storage Design

## Goal

Use the two user-provided Alibaba Cloud OSS buckets as the production file boundary:

- `zxjx-public` stores resources intentionally available without authentication.
- `zxjx-private` stores project attachments and never permits anonymous object reads.

Credentials are read only from `C:\Users\11242\Desktop\oss.txt` by an explicit deployment/configuration command. They must not be committed, printed, copied into generated evidence, or written to repository files.

## Chosen Approach

The repository already supports Alibaba OSS through the S3-compatible client and already distinguishes direct public URLs from presigned private URLs through `enablePublicAccess`. Reuse that implementation with two explicit file configurations instead of proxying OSS content through the application.

The public configuration uses `zxjx-public` with `enablePublicAccess=true`. The private configuration uses `zxjx-private` with `enablePublicAccess=false`. The existing master configuration remains the public default for backward-compatible generic uploads; project attachment uploads select the private configuration explicitly.

## Storage Contract

Each `infra_file` record must retain the exact `configId` that uploaded the object. URL signing must resolve the client from that record rather than from the current master configuration.

Public records store a stable public OSS URL. Private records store a stable canonical object URL without query credentials. A fresh presigned GET URL is generated only after authorization and is never persisted as the canonical URL.

Project attachment records store the validated `fileId` in addition to display metadata. URL parsing is not an authorization or identity mechanism.

## API Flow

Public upload and reads keep the current behavior:

1. An authenticated uploader sends a public upload request.
2. The file service selects the public OSS configuration.
3. The response contains the stable public OSS URL.

Project attachment flow is private from its first write:

1. PC/H5 uploads through a private-upload contract.
2. The file service selects the private OSS configuration and stores a canonical URL.
3. Project attachment creation validates the file record and stores its `fileId`.
4. Listing attachment metadata never exposes a reusable raw private URL.
5. A dedicated project attachment download-url endpoint resolves the attachment and its project, applies existing tenant, menu, and project data permissions, then requests a short-lived presigned OSS GET URL for that exact `fileId`.

The private signing endpoint belongs to the project module because the infra module cannot decide whether a user may view a specific project.

## Authorization Rules

- `zxjx-public` may be read anonymously by design.
- `zxjx-private` bucket ACL must be private.
- Anonymous access to a private canonical object URL must fail at OSS.
- A logged-in user without project visibility must not receive a signed URL.
- Cross-tenant attachment lookup must not reveal whether the attachment exists.
- Signed URLs use a bounded lifetime and are generated only after every authorization check succeeds.
- The legacy `/infra/file/{configId}/get/**` whitelist must never provide a fallback path to an OSS private object.

## Configuration And Secrets

Add an idempotent configuration command that parses the external secret file, validates required fields, verifies the endpoint and both expected bucket names, and upserts exactly two `infra_file_config` records. It must fail before mutation on malformed input and redact AccessKey material from all output.

The command may perform bounded non-destructive OSS checks against both buckets. Bucket ACL or policy changes require explicit confirmation and must be verified after application. No credential value is stored in source-controlled SQL, YAML, Markdown, test fixtures, or logs.

## Migration

Existing public files remain public. Existing files referenced by `project_attachment_record` are matched to canonical `infra_file` records, assigned `fileId`, copied to the private bucket when necessary, and switched only after upload verification succeeds. Migration is idempotent and records counts for selected, copied, updated, skipped, and failed rows.

Failure leaves the original reference intact and reports the exact record without exposing credentials or signed query strings. Deleting an attachment association does not make its underlying object public.

## Testing And Audit

Implementation starts with failing tests for:

- correct public/private configuration selection;
- canonical private URL persistence without signatures;
- signing through the file record's own `configId`;
- anonymous private object denial;
- authorized project download success;
- same-tenant unauthorized and cross-tenant denial;
- expired or tampered presigned URL denial;
- migration idempotency and fail-loud counters;
- secret scanner zero findings.

Final verification includes focused Java tests, configuration-script tests, an OSS probe using disposable objects under a run-scoped prefix, cleanup verification, and an independent security review. No pressure test is part of this work.

## Out Of Scope

- Changing public assets to authenticated blob downloads.
- Storing OSS credentials in repository configuration.
- Making project authorization decisions inside the infra module.
- Re-enabling the cancelled O13 load test.

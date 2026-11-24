# Threat Model

## Assets

Tenant records, student/employee PII, credentials and JWT keys, payment state, uploaded documents, notification credentials, database backups, monitoring data, and platform-admin capabilities.

## Trust boundaries

1. Internet/reverse proxy to backend.
2. Tenant JWT to application authorization and tenant/branch context.
3. Platform-admin JWT to admin controllers and admin database.
4. Backend to PostgreSQL, Redis, ClamAV, SMTP/SMS/payment providers.
5. CI runner to artifact registry and OCI host.
6. OCI host users/Docker daemon to persistent volumes and environment files.

## Principal threats and controls

- Broken object/function authorization: explicit method authorities, server-side tenant/branch checks, negative tests.
- Credential/token theft: strong environment secrets, short lifetimes, revocation, redacted logs, protected admin route.
- Malicious uploads: size/type/signature checks, private storage, ClamAV fail-closed, safe downloads.
- Payment forgery/replay: provider signature verification, amount/currency/tenant validation, idempotency.
- Dependency/image compromise: pinned versions, SAST/SCA/secret/container scans, SBOM and provenance.
- Resource exhaustion: bounded pagination/uploads, Redis rate limiting, container limits, conservative monitoring intervals.
- Backup compromise: restrictive permissions, encryption and off-host access controls required.

## Residual risks

Application-level tenant isolation lacks verified staging coverage; OCI firewall/SSH and authenticated monitoring access require host evidence; runtime scanner and payment behavior cannot be validated on this Windows workstation.

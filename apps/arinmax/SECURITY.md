# ARINMAX — security and privacy

- Treat all scans as read-only until explicit action confirmation. Never assume an unknown file is disposable.
- Use MediaStore and SAF first. Broad storage access, package visibility, usage access and any optional privileged integration require a justified scope and policy review.
- Do not claim normal Android applications can clear every other app's private cache or force-stop every app. No root requirement for the core application.
- Keep private files, personal media and file names on device. No telemetry or uploads by default.
- Do not include hard-coded shared promo code, API credentials, release signing keys or passwords. If owner activation is added later, use the existing secure verifier; no actual integration yet.
- Signing material is excluded from Git history, including private source archives. Use secure key backup and repository secrets for release operations.
- Do not make changes to any existing RaSaSeR application.

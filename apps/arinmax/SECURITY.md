# ARINMAX — security and privacy

- Strict local runtime: no INTERNET, cloud API, external website links, account, advertisements, premium verifier or remote configuration.
- First-launch permission hub explains actual permissions; Android presents its own separate dialogs and settings pages. Full setup requires media, usage access and an authorized local folder; limited mode is explicitly selectable and denied features remain unavailable. No repeated forced permission prompts or bypass.
- MediaStore and SAF first; local document provider allowlist excludes cloud providers. No MANAGE_EXTERNAL_STORAGE, QUERY_ALL_PACKAGES, accessibility, root, microphone or location in v0.1.0. Evaluate broad access against actual core use and Play declaration before adding. Cannot read other apps' protected data by requesting permissions after install.
- All scans read-only in v0.1.0. Never automatically delete unknown files, or delete the last duplicate. Future destructive actions require explicit user selection and Android approval when applicable.
- Media and folder scans are separate to prevent counting the same file twice across sources. Scan cap 50,000 entries; unreadable queries and partial scope disclosed.
- Raw filenames, package names, media contents, metadata values and Android platform UI are not automatically machine-translated. App-owned labels and instructions use bundled six-language resources.
- No signing secrets in public or private Git history. No changes to other applications.

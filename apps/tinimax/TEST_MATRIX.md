# TINIMAX v0.12.0 — release acceptance

Status at checkpoint: v0.11.0 CI successful (46579810114). v0.12.0 CI and Android runtime outcomes pending. Synthetic media generation and codec inspection verified on host with FFmpeg/ffprobe; this is NOT Android playback evidence.

## Automated runtime coverage configured
| Fixture | Codec | Expected engine |
|---|---|---|
| tone.mp3 | MP3 | Media3, VLC software |
| tone.wav | PCM S16LE | Media3 |
| tone.flac | FLAC | Media3, VLC software |
| tone.ogg | Opus | Media3 |
| sample.mp4 | H.264/AAC | Media3, VLC software |
| sample.mkv | H.264/AAC | Media3, VLC software |
| sample.avi | MPEG-4/MP3 | VLC software |
| sample.webm | VP8/Opus | Media3, VLC software |
| sample.srt | SubRip UTF-8 | VLC attach and delay |

Runtime suite checks advancing playback position, duration, seek, pause/resume, manual engine switch and subtitle track availability; it does not measure rendered frame quality or verify automatic fallback on every malformed/unsupported file. Includes brand resource and six-language/RTL assertions. Emulator API 35 x86_64 only; not evidence of ARM physical device behavior.

## Additional mandatory validation
- Physical ARM64 and, where supported, ARM32 devices; API 26, recent Android 15/16, 16 KB page device.
- H.265/HEVC, AV1, VP9, MPEG-2, legacy WMV/FLV/RMVB, 4K/60/HDR and unusual profiles; hardware/software compatibility, actual rendered frames, seek and audio/video sync.
- Real audio quality, EQ bands, sound delay and headset/Bluetooth controls, screen off, audio focus, interruptions, sleep, background and PiP.
- ASS/SSA styles, SRT/VTT encoding, multiple tracks; automatic fallback and corrupt media handling.
- Physical storage providers, cancellation, rename/delete consent, USB/SD, source integrity during move. Never auto-delete source before verified copy and user approval.
- Vault threat review, Keystore PIN/biometric lifecycle, tamper/replay/corruption, screen lock, no plaintext cache, privacy in widget/notification; both engines, large files and seeking.
- All six locales, long text, RTL, widget sizing, tablet landscape, original high-resolution artwork.
- Performance measurement: collect CPU, memory, dropped frames, battery and APK size on specified test devices; do not publish invented metrics.
- Distribution: exact native decoder inventory, third-party license notices and corresponding source where required; codec patent review; signing key outside public repository, release APK/AAB signature, Play Console validation.

Record device, OS, engine, fixture checksum, observed outcome and date per test before marking passed. No release-readiness claim solely from a debug build.

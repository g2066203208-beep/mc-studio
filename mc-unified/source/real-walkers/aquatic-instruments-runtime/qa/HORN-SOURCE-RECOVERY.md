# Recover the local horn samples

Use the stereo ZIP linked by the [University of Iowa horn catalog](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISHorn2012.html), not the older archive of grouped notes. Save it locally as `horn-ff.zip`. Verified upstream archive SHA-256: `b15b7a2457ab93440bca2f74fbb7c0def4399b9f95ac14471e29809c1decac7d`.

1. Run `python3 qa/audit_horn_source.py <source_dir>` with NumPy and FFmpeg to verify pitch and write the private per-note hash inventory.
2. For horn QA only, initialize the local audio staging directory with `assets/aquaticorchestra/sounds.json` containing `{}`. If running with an existing authorized instrument atlas use its existing sound index instead and retain the other instrument entries.
3. Run `python3 stage_horn_notes.py <source_dir> <local_audio_dir>` and supply the local staging directory to the source client. Do not check in the archive, private manifest, or rendered samples.

Re-tested against the official stereo ZIP: 44 independently decoded source takes; maximum absolute median pitch error against A440 in the audit was 36.85 cents; all 44 staged Ogg files decoded, totaling 1,218,192 bytes. No pitch shifting, fallback instruments, executable package or live gameplay was used for this check.

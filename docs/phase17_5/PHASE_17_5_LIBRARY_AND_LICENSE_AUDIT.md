# Phase 17.5 — Library and licence audit

## Runtime dependencies (unchanged in Phase 17.5)

No dependency was added in Phase 17.5. The APK still contains only AndroidX, Jetpack Compose (including
`material-icons-extended`), Kotlin coroutines and `androidx.exifinterface`, as in Phases 05–17 (Apache-2.0).

## Third-party material consulted

| Material | Licence | How SCAI used it | Obligation |
|---|---|---|---|
| libgphoto2 (O1) | LGPL-2.1-or-later | Read for property codes and value names: numbers and short labels. No source code copied or linked. | None for facts (numeric codes and their meanings are not copyrightable expression). Attribution kept in code comments. |
| lclevy/sony_raw (O2) | GPL-3.0 | Read as format documentation. No code copied. | None. Cited. |
| LibRaw (O3) | LGPL-2.1 or CDDL-1.0 | Algorithm read to *check* SCAI's own Kotlin decoder. Nothing linked or copied. SCAI's code is an independent implementation of a documented bit layout. | None for an independent implementation. Cited in the decoder's KDoc. |
| colour-science (O4) | BSD-3-Clause | S-Log3 constants cross-checked (already in SCAI since Phase 10) | None. Cited. |
| ARRI LogC False Color specification (R1) | ARRI document; published for implementers ("would, for example, allow a user to implement the algorithm into their software") | Method (zones in stops around 18 % grey on the log signal) applied to Sony S-Log3. ARRI's tables are not copied. | None. Cited. |
| Sony Camera Remote SDK (S1/S2) | Sony licence: no reverse engineering, binary-only redistribution | **Not used.** No Android build exists. | — |
| FFmpeg (O5) | LGPL-2.1 (GPL if `--enable-gpl`) | **Not integrated** (deferred) | If integrated: dynamic linking, ship exact sources, About-box notice, no reverse-engineering ban in the EULA. Check AC-3/HEVC patent exposure. |
| Blackmagic RAW SDK (B1) | Free; Mac/Windows/Linux | Not used | — |

## Risk notes

- Using libgphoto2's numbers relies on reverse-engineered behaviour, labelled as "RE" evidence in the
  compatibility matrix. Sony's own reference (S3) would replace it.
- No GPL code is in the APK, so the APK's licensing is unchanged.

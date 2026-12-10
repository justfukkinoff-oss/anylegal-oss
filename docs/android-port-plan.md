# Android port: direct APK / F-Droid

This document records the port of AnyLegal OSS to a native Android app, the
replacement of Docker, and the legal focus of the app.

Status: two flavors build from one codebase (`direct` and `foss`), CI publishes
both arm64 APKs, and the F-Droid metadata tree is in `metadata/`. The proot
runtime has not been run on a physical device yet. See "Not verified".

## Decision

Ship a **direct APK / F-Droid** app, 64-bit ARM only. Play policy does not apply
because the app downloads and runs an Ubuntu rootfs.

- UI: Jetpack Compose, Kotlin.
- Agent loop: Kotlin, OpenAI-compatible HTTP, function calling.
- Code execution: **proot Ubuntu arm64 rootfs**, downloaded on demand. No Docker.
- Optional remote tools: MCP over HTTP.
- Legal focus: pro se US criminal defense and federal habeas corpus (§ 2254 and
  § 2255).

## Why Docker goes away and what replaces it

Docker was used in two places: the `run_code` sandbox and the LibreOffice
service. On a phone there is no daemon and no namespaces.

| Server | Android |
|---|---|
| `docker run --rm --network none anylegal-sandbox` | `proot -r rootfs ... python3 /sandbox/code.py` |
| `docker compose` for backend, frontend, LibreOffice | one app process; each service becomes an in-process Kotlin component |
| `libreoffice-service` container | optional `pandoc` / `python-docx` inside the rootfs, or an MCP/remote API |
| `/app/data`, `.env` | app private storage, `SharedPreferences`, Keystore for secrets |
| SSE chat stream to a browser | direct model call from the app |

`TaskClass` decides the driver:

| Task | Driver |
|---|---|
| Deadline math, gate checks, checklists | NATIVE (Kotlin, offline) |
| Python, Node, DOCX build, PDF text | PROOT (rootfs) |
| Court records, citation lookup, anything networked and specialised | MCP |
| Reasoning and drafting | REMOTE_API |

## Two flavors

One codebase, two distribution tracks, one versionCode and versionName in
`android/app/build.gradle.kts`.

| | `direct` | `foss` |
|---|---|---|
| proot | bundled in `src/direct/jniLibs` (fetched at build time, never committed) | absent |
| Ubuntu rootfs | optional download | absent |
| Shell tab | install and run commands | explains what is missing |
| Signing | `ANYLEGAL_KEYSTORE*` when set, else debug key | debug key, no secrets needed |
| Native code | proot libs + `libanylegal_abi.so` | `libanylegal_abi.so` only |

`libanylegal_abi.so` is compiled from `src/main/cpp/abi.c` in every flavor. It
keeps the APK arm64-only and gives F-Droid a source-built native library, so the
foss APK is not a blob-carrier.

### Where proot and the rootfs come from

The split is set by the kernel, not by policy. Android 10 and later refuse
`execve()` on any file the app wrote, so proot and its loader must be packaged
native libraries (`jniLibs/arm64-v8a/libproot_exec.so`, `libproot_loader.so`,
extracted to `nativeLibraryDir`). Both flavors carry them; a downloaded proot
fails with EACCES on every modern phone. This is the same arrangement the
RikkaLaw-US app uses for its tested Debian install.

The guest rootfs needs no `execve()`: proot loads the guest binaries with ptrace.
So the rootfs is the one part that arrives as a user-initiated download.

| asset | size | pinned in |
|---|---|---|
| `anylegal-rootfs-arm64.tar.gz` (Ubuntu 24.04 arm64 base + python3, python-docx, lxml, pandoc) | ~154 MB | `ReleaseAssets.ROOTFS_SHA256` |

`RootfsInstaller.fetch` hashes the bytes while they arrive and throws
`ChecksumMismatchException` before anything is extracted. The Shell tab shows
absent, downloading, error and ready states, and offers one apt step for the
legal packages. The legal tools, chat, workspace and MCP never depend on the
download.

The rootfs job in CI runs only when `scripts/build-rootfs.sh` changes, so the
published bytes stay equal to the pin. Update the pin in the same change that
rebuilds the asset, and never loosen the check.

### Case documents

`Add documents` on the Chat tab opens the system picker (`OpenMultipleDocuments`,
no permission needed) and copies the chosen files into app storage:
`filesDir/workspace`. That folder is bound to `/workspace` in proot
and is the input folder of `run_code`.

`workspace_read` turns a file into text with no dependency: DOCX by reading
`word/document.xml` from the zip, text formats as UTF-8. PDF text goes through
`pdftotext` inside the shell, so a missing rootfs gives a clear message instead of
a wrong answer. `ProSePrompt` tells the agent to read a document before it talks
about it and never to guess its contents.

What F-Droid main still needs: proot, libtalloc and libandroid-shmem compiled
from source inside the build instead of fetched as Termux packages. Until then
the `foss` flavor is not F-Droid-main clean.

## F-Droid

`metadata/ai.anylegal.prose.yml` holds the listing fields and the build recipe
(`subdir: android`, `gradle: - foss`, `ndk: 26.1.10909125`). The text lives in
`metadata/en-US/`: title, short and full description, plus
`changelogs/<versionCode>.txt`.

A human still has to open the merge request against fdroiddata and reply to the
reviewers about `LICENSE-ADDITIONAL-TERMS.md`. F-Droid builds the app itself and
re-signs it, so our signing secrets never reach them.

## Modules

```
android/app/src/main/java/ai/anylegal/prose/
  MainActivity.kt              single activity, Compose
  AppViewModel.kt              state, install, chat
  SettingsStore.kt             base URL, key, model, MCP, rootfs URL
  runtime/TaskRuntime.kt       TaskClass, TaskRequest, TaskResult, drivers
  runtime/ProotRuntime.kt      proot command line, sandbox dirs, timeouts
  runtime/RootfsInstaller.kt   download + tar.gz extract + /etc patch
  runtime/McpRuntime.kt        JSON-RPC over HTTP: initialize, tools/list, tools/call
  agent/AgentCore.kt           tool-calling loop
  agent/ToolRegistry.kt        tool specs and routing
  agent/ProSePrompt.kt         system prompt for the legal focus
  legal/LegalTools.kt          AEDPA math, appeal deadline, gate screen
  ui/                          chat, shell, legal desk, settings
```

## Why the proot binary is a `.so`

Android 10 and later refuse `execve()` on files in the app data directory. The
one executable location is `nativeLibraryDir`, and the only way to put a file
there is `jniLibs/<abi>/lib*.so` with `useLegacyPackaging = true`.

So `android/scripts/fetch-proot.sh` downloads the Termux proot package, verifies
the SHA-256, copies `proot` to `libproot_exec.so` and the loader to
`libproot_loader.so`, adds `libtalloc.so` and `libandroid-shmem.so`, and patches
the dynamic section with `patchelf` so both resolve from `$ORIGIN`.

The guest rootfs does not need `execve`: proot loads the guest binaries itself.

## Rootfs

`scripts/build-rootfs.sh` runs `debootstrap --arch=arm64 --foreign` on the CI
runner, then finishes the install under `qemu-user-static`, adds `python3`,
`python3-docx`, `python3-lxml`, `python3-openpyxl`, `pandoc`, `poppler-utils`,
and packs a `tar.gz`.

CI attaches the tarball and the APK to the rolling release `android-latest`. The
app downloads the rootfs from
`https://github.com/<owner>/<repo>/releases/latest/download/anylegal-rootfs-arm64.tar.gz`.
The URL is editable in Settings, so a self-hosted or F-Droid build can point
somewhere else.

LibreOffice is not in the rootfs: about 700 MB and slow under proot. DOCX work
uses `python-docx` and `pandoc`; conversion from `.doc` needs a remote service or
an MCP tool.

## Legal focus

The app opens on a criminal-defense and habeas assistant.

- `legal/LegalTools.kt` implements the § 2244(d)(1) / § 2255(f) one-year rule with
  triggers A–D, tolling, the mailbox rule and equitable tolling; the Fed. R. App.
  P. 4(b) notice of appeal date; and a gate screen for custody, exhaustion,
  timeliness, procedural default, § 2244(b)/(h), § 2253(c) and § 2254(d).
- The server keeps the same logic in
  `backend/anylegal_oss/workspace/tools/habeas_tools.py`, exposed as
  `legal_deadline`, `appeal_deadline` and `habeas_screen`.
- Two new SKILL.md files: `pro-se-criminal-defense` and `federal-habeas-corpus`.

Every result carries a "not legal advice, verify the statute" notice. The app
does not invent citations and must mark unverified cites.

## Build

```bash
# proot binaries into jniLibs (required for a working APK)
bash android/scripts/fetch-proot.sh

# APK
cd android && ./gradlew assembleRelease          # app-release.apk, arm64 only

# rootfs (needs root, qemu-user-static, debootstrap)
sudo bash scripts/build-rootfs.sh out
```

GitHub Actions: `.github/workflows/android.yml` builds both and publishes the
rolling release. Run it from the Actions tab with **Run workflow** after the
branch reaches `main`.

## Not verified

These need a real device. The code builds; nobody has run it on a phone.

1. proot starts from `nativeLibraryDir` with `$ORIGIN` rpath and loads
   `libtalloc.so` / `libandroid-shmem.so`. If it fails, the alternative is to
   build proot from the Termux source with the NDK and link talloc statically.
2. The tarball unpacks with correct symlinks and modes on ext4/f2fs app storage.
3. Python, pandoc and `python-docx` run inside the rootfs at usable speed.
4. Android 12+ phantom-process killer: a long `pip install` may be killed. Keep
   commands short.
5. Model tool calling on the chosen provider accepts `tools` with the schemas in
   `ToolRegistry`.

## Next steps

1. Install the APK on an arm64 phone and run `python3 -V` from the Shell tab.
2. Time `python-docx` building a 20-page DOCX inside proot.
3. Add a DOCX reader UI for files the agent writes into the workspace.
4. Add F-Droid metadata (`metadata/<appid>.yml`) and a reproducible build recipe:
   F-Droid needs the proot source, so vendor the Termux build recipe or the
   patch set in `android/scripts`.

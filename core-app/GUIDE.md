# aznd: repo, build and release guide

## Project layout

```
aznd/                  repo root (git)
├── core-app/       the Gradle project: every Android, desktop and iOS build runs here
│   ├── composeApp/    shared app code (commonMain) + androidMain / desktopMain / iosMain
│   └── androidApp/    Android app shell (manifest, icons, release signing)
├── iosApp/            Xcode app shell (generated from project.yml with XcodeGen)
├── branding/          logo/banner SVG masters + geom.py
├── docs/              SIGNING.md, IOS_SIDELOAD.md
└── testdata/          sample_data.json and friends
```

### Why you run things from `core-app/`

`core-app/` is the **Gradle root**: `settings.gradle.kts`, `gradlew` and `gradle/` live there. Gradle only
knows the modules (`:composeApp`, `:androidApp`) when it starts from that folder. The desktop app isn't a
separate project. It's the `jvm("desktop")` target of `:composeApp`, the same module that produces the
Android code and the iOS framework. Running `./gradlew` from the repo root finds no build. (The folder was
called `android-app` until it held every platform's build.)

## Git and GitHub changes

- **`.gitignore` (root):** build output (`build/`, `.gradle/`, `.kotlin/`, Xcode `DerivedData`, `xcuserdata`),
  built apps (`*.apk`, `*.aab`, `*.ipa`), machine files (`local.properties`), secrets (`*.jks`, `*.keystore`,
  `.env`), the generated `iosApp/aznd.xcodeproj/`, and all of `.idea/` **except** `codeStyles/` and
  `inspectionProfiles/` (shared formatting and inspections).
- **Removed** the old backup archives (`app/src/main.zip`, `.../aznd.zip`); copies are in `~/aznd-old-backups`.
- **Removed CI** (`.github/workflows/build.yml`): its Android setup step was broken (the
  `setup-android` action asked for a removed SDK package), which produced the failing checks. Clear old run
  marks with `gh run list --limit 100 --json databaseId -q '.[].databaseId' | xargs -n1 gh run delete`.
- **Release signing:** release builds refuse to build without your key (debug builds don't need it). See
  `docs/SIGNING.md`. Your key and passwords go in `~/.gradle/gradle.properties`, never in the repo:
  ```
  aznd.keystore=/home/ash/keys/aznd-release.jks
  aznd.keystore.password=...
  aznd.key.alias=aznd
  aznd.key.password=...
  ```
- **Signed commits (Verified on GitHub):** SSH signing with `~/.ssh/id_ed25519_signing`, with
  `commit.gpgsign=true` set globally and the key added to GitHub as a *Signing key*. Check with
  `git log --show-signature -1`. Optional: a repo ruleset "Require signed commits" on `main` (checks new
  pushes only, so old history is fine).

## One-time machine setup (Arch)

```
sudo pacman -S --needed jdk21-openjdk
```

`~/.gradle/gradle.properties` (besides the signing lines):

```
org.gradle.jvmargs=-Xmx4g -Djava.net.preferIPv4Stack=true -Dfile.encoding=UTF-8
systemProp.java.net.preferIPv4Stack=true
systemProp.org.gradle.internal.http.connectionTimeout=180000
systemProp.org.gradle.internal.http.socketTimeout=180000
org.gradle.java.installations.auto-download=false
```

(IPv4 fixes the earlier download timeouts; the build itself needs a JDK 21.) You don't need to install Gradle;
`./gradlew` downloads the right version.

## Building and running

All commands below run from `~/Projects/aznd/core-app`.

### Android

| What | Command | Output |
|---|---|---|
| Debug APK (testing) | `./gradlew :androidApp:assembleDebug` | `androidApp/build/outputs/apk/debug/` |
| Install on a phone | `./gradlew :androidApp:installDebug` | (USB debugging on) |
| Release APK | `./gradlew :androidApp:assembleRelease` | `androidApp/build/outputs/apk/release/androidApp-release.apk` |
| Release bundle (Play) | `./gradlew :androidApp:bundleRelease` | `androidApp/build/outputs/bundle/release/` |

Release needs the signing key (above). Check a release signature with
`apksigner verify --print-certs <apk>`.

### Desktop (Linux)

| What | Command |
|---|---|
| Run | `./gradlew :composeApp:run` |
| Run with live UI reload | `./gradlew :composeApp:hotRunDesktop` |
| Run with sample data | `AZND_SEED=../testdata/sample_data.json ./gradlew :composeApp:run` |
| Standalone app folder | `./gradlew :composeApp:createDistributable` → `composeApp/build/compose/binaries/main/app/aznd/bin/aznd` |
| `.deb` (Debian/Ubuntu) | `./gradlew :composeApp:packageDeb` |
| Shared-code tests | `./gradlew :composeApp:desktopTest` |

Desktop data lives in `~/.local/share/aznd`, settings in `~/.config/aznd` and caches in `~/.cache/aznd`. File
dialogs need a desktop portal (`xdg-desktop-portal-gtk`/`-hyprland`) or `zenity`.

### iOS

iOS targets are **off on Linux** (faster syncs, no iOS compiler download) and on automatically on a Mac.

- **Compile-check the iOS code on Linux:** `./gradlew -Paznd.ios=true :composeApp:compileKotlinIosArm64`
- **Build the app (needs a Mac with Xcode):**
  ```
  brew install xcodegen
  cd ../iosApp && xcodegen generate && cd ..
  xcodebuild -project iosApp/aznd.xcodeproj -scheme aznd -configuration Release \
    -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath build/ios \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" build
  mkdir -p ipa/Payload && cp -R build/ios/Build/Products/Release-iphoneos/aznd.app ipa/Payload/
  (cd ipa && zip -qry ../aznd-unsigned.ipa Payload)
  ```
  (run from the repo root). For development, open `iosApp/aznd.xcodeproj` in Xcode and press Run; its build
  phase calls Gradle to build the shared framework.
- **Install on an iPhone:** sideload `aznd-unsigned.ipa` with SideStore (via iloader) or Impactor; see
  `docs/IOS_SIDELOAD.md`. A free Apple ID re-signs every 7 days (SideStore does it for you).

## Before a release (checklist)

1. `./gradlew :composeApp:desktopTest :androidApp:assembleDebug` passes.
2. `./gradlew -Paznd.ios=true :composeApp:compileKotlinIosArm64` passes.
3. Bump `versionCode` / `versionName` in `androidApp/build.gradle.kts` (and `MARKETING_VERSION` /
   `CURRENT_PROJECT_VERSION` in `iosApp/project.yml`).
4. `./gradlew :androidApp:assembleRelease` (or `bundleRelease`) and `:composeApp:createDistributable`.
5. On a Mac, build the `.ipa` as above.
6. Commit (signed), tag `vX.Y` (signed tags are on too), push.

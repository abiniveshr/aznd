# Installing aznd on iPhone / iPad (sideloading)

aznd is not on the App Store. CI builds an **unsigned** `.ipa`; a sideloading tool signs it with your
own Apple ID when it installs it. Requires iOS / iPadOS **15.0 or later**.

## 1. Get the .ipa

**From CI (no Mac needed):** open the latest successful run of the `build` workflow on GitHub and
download the artifact **`aznd-ios-unsigned-ipa`**. Unzip it; inside is `aznd-unsigned.ipa`.

**Building it yourself (needs a Mac with Xcode):**

```sh
brew install xcodegen
cd iosApp && xcodegen generate && cd ..
xcodebuild -project iosApp/aznd.xcodeproj -scheme aznd -configuration Release \
  -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath build/ios \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" build
mkdir -p ipa/Payload && cp -R build/ios/Build/Products/Release-iphoneos/aznd.app ipa/Payload/
(cd ipa && zip -qry ../aznd-unsigned.ipa Payload)
```

For day-to-day development on a Mac, open `iosApp/aznd.xcodeproj` (after `xcodegen generate`), pick
your team under *Signing & Capabilities*, and run on a device or simulator. The Xcode build phase calls
Gradle (`:composeApp:embedAndSignAppleFrameworkForXcode`) to build the shared Kotlin framework.

## 2. One-time setup on Linux

Both tools talk to the device over USB through **usbmuxd**:

```sh
sudo apt install usbmuxd        # Debian/Ubuntu; most distros already ship it
```

Plug the device in, unlock it and tap **Trust** when asked.

## 3a. Install with SideStore via iloader (recommended)

SideStore lives on the device and re-signs aznd there, so after setup you do not need the computer
every week.

1. Install **iloader** from its official releases (https://iloader.app or github.com/nab138/iloader).
2. Open iloader with the device plugged in, sign in with your Apple ID, and choose **Install SideStore**.
   iloader also imports the certificate and places the pairing file SideStore needs.
3. On iOS 16+, turn on **Settings → Privacy & Security → Developer Mode** (the device restarts), then
   trust your Apple ID under **Settings → General → VPN & Device Management**.
4. Open SideStore, sign in with the same Apple ID, and refresh it once (tap the day counter).
5. Copy `aznd-unsigned.ipa` to the device (Files, AirDrop, a cloud drive…), then in SideStore:
   **My Apps → +** and pick the file.

SideStore refreshes aznd in the background before it expires. Updating aznd = install the new `.ipa`
the same way; your data is kept because the bundle id (`com.ashrdev.aznd`) stays the same.

## 3b. Install directly with Impactor

Impactor (formerly PlumeImpactor) signs and installs the `.ipa` straight from the computer.

```sh
flatpak install flathub dev.khcrysalis.PlumeImpactor
flatpak override --user --device=all dev.khcrysalis.PlumeImpactor   # USB access for the sandbox
flatpak run dev.khcrysalis.PlumeImpactor
```

Sign in with your Apple ID, select `aznd-unsigned.ipa`, choose the device and install. Then do step 3
of 3a (Developer Mode and trusting the profile). Impactor can also install SideStore itself if you
prefer the on-device refresh from 3a.

## Free Apple ID limits

- Apps signed with a free Apple ID expire after **7 days**. SideStore refreshes them for you;
  with Impactor alone, reinstall before the week is up (data is kept).
- A free Apple ID can have at most **3 sideloaded apps** active at once (SideStore counts as one).
- Many people use a separate Apple ID for sideloading; the tools only send your credentials to Apple.

## What works on iOS

Same shared UI as Android and desktop: workouts, history, dashboard, nutrition, themes and decor, Flex
posters. Data is stored inside the app (Application Support) and survives updates; use
*Settings → Manage data → Export* for backups.

Differences on iOS for now:

- **Flex video export** is not available (posters export as images). Video playback works.
- **Notifications** (active workout, rest timer, reminders) are not implemented yet.
- **Photos:** picking from the library and taking a photo work; there is no crop step, and
  "record video" opens the video library instead of the camera.
- **Saving an export:** iOS has no "Save as" dialog, so exports open the share sheet; choose
  *Save to Files*.
- **Back:** use the in-app back arrow (there is no system back button on iOS).

## Browser-streamed testing (optional, not in CI)

Appetize-style browser testing is **not** part of the default build. If needed, set it up temporarily:
build a **simulator** app (`-sdk iphonesimulator`), zip `aznd.app`, and upload it to the service by
hand. Nothing in this repo depends on it.

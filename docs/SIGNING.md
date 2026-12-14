# Signing

Two separate things: the **app signing key** (proves an APK is yours; Android refuses updates signed by
a different key) and **commit signing** (GitHub shows your commits as *Verified*).

## 1. Android release key

Release builds (`assembleRelease`, `bundleRelease`) **fail** unless the release key is configured.
Debug and `device` builds keep using the Android debug key, so tests, CI and quick installs need no secrets.
The key and its passwords never go in the repo.

### Create the key (once)

```sh
mkdir -p ~/keys && chmod 700 ~/keys
keytool -genkeypair -v -storetype PKCS12 -keystore ~/keys/aznd-release.jks \
  -alias aznd -keyalg RSA -keysize 4096 -validity 10000
```

PKCS12 keystores use one password for the store and the key; use it for both settings below.

**Back it up** (password manager + an offline copy). If the key is lost, installed copies of aznd can no
longer be updated: users would have to uninstall (losing data) and install a new app.

### Local builds

Add to `~/.gradle/gradle.properties` (your home folder, not the project), then `chmod 600` it:

```properties
aznd.keystore=/home/ash/keys/aznd-release.jks
aznd.keystore.password=YOUR_PASSWORD
aznd.key.alias=aznd
aznd.key.password=YOUR_PASSWORD
```

```sh
cd android-app && ./gradlew :androidApp:assembleRelease
```

Output: `androidApp/build/outputs/apk/release/androidApp-release.apk`. Check the signature with
`apksigner verify --print-certs <apk>` (in the Android SDK `build-tools`).

### CI (GitHub Actions)

The `android-and-desktop` job also builds and uploads a signed release APK (`aznd-release-apk`) when these
repository secrets exist; otherwise the step is skipped. Set them with the GitHub CLI from the repo folder:

```sh
base64 -w0 ~/keys/aznd-release.jks | gh secret set AZND_KEYSTORE_BASE64
gh secret set AZND_KEYSTORE_PASSWORD
gh secret set AZND_KEY_ALIAS --body aznd
gh secret set AZND_KEY_PASSWORD
```

(or GitHub → repo → Settings → Secrets and variables → Actions). Secrets are not given to pull requests
from forks, so outside contributors can't build signed releases.

The same names also work as environment variables locally: `AZND_KEYSTORE` (a path),
`AZND_KEYSTORE_PASSWORD`, `AZND_KEY_ALIAS`, `AZND_KEY_PASSWORD`.

iOS needs no key here: SideStore / Impactor sign the `.ipa` with your Apple ID when installing
(see `IOS_SIDELOAD.md`). The Linux `.deb` is unsigned.

## 2. Verified commits (SSH signing)

Needs Git 2.34+.

```sh
ssh-keygen -t ed25519 -C "you@example.com" -f ~/.ssh/id_ed25519_signing
git config --global gpg.format ssh
git config --global user.signingkey ~/.ssh/id_ed25519_signing.pub
git config --global commit.gpgsign true
git config --global tag.gpgsign true
gh ssh-key add ~/.ssh/id_ed25519_signing.pub --type signing --title "commit signing"
```

(or GitHub → Settings → SSH and GPG keys → New SSH key → Key type **Signing Key**.)
`git config user.email` must be an email that is verified on your GitHub account, or GitHub shows the
commit as *Unverified*.

Check signatures locally:

```sh
echo "$(git config user.email) $(cat ~/.ssh/id_ed25519_signing.pub)" >> ~/.ssh/allowed_signers
git config --global gpg.ssh.allowedSignersFile ~/.ssh/allowed_signers
git log --show-signature -1
```

Sign commits made before this was set up (only if they are not pushed yet):

```sh
git rebase --exec 'git commit --amend --no-edit -S' main
```

### Enforce it on GitHub

Repo → Settings → Rules → Rulesets → New branch ruleset, target the default branch, enable
**Require signed commits** (and **Block force pushes**, and **Require status checks to pass** with the
`android-and-desktop` job). Optionally turn on *vigilant mode* (Settings → SSH and GPG keys) so any
unsigned commit under your name is flagged.

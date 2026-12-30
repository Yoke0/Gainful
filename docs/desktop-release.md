# Desktop Release Guide

This guide covers desktop packaging, signing, and release verification. The desktop app is built
with Compose Multiplatform and jpackage. The supported matrix is:

| Platform | Architecture | Minimum |
| --- | --- | --- |
| macOS | arm64 | macOS 13 |
| Windows | x64 | Windows 10 |
| Linux | x64 | Ubuntu 22.04 |

Compose Multiplatform 1.13 supports macOS arm64 only, so this release does not ship an Intel Mac
build. Windows and Linux arm64 builds are not produced yet.

## Version and data

`VERSION_NAME` in `gradle.properties` is the desktop package version. A tag push must match it:
`v1.4.2` requires `VERSION_NAME=1.4.2`.

Tag releases also require `SERVER_BASE_URL`; it is compiled into the Android and desktop builds.
`workflow_dispatch` can omit it for an unsigned dry run.

Desktop data is stored outside the install directory:

- macOS: `~/Library/Application Support/Gainful`
- Windows: `%LOCALAPPDATA%\Gainful`
- Linux: `${XDG_DATA_HOME:-~/.local/share}/gainful`

The first launch migrates legacy `gainful.db` and `gainful.datastore_pb` files from
`java.io.tmpdir`. The desktop release does not ship an auto-updater.

## Build locally

```bash
./gradlew :desktopApp:packageDmg
./gradlew :desktopApp:packageMsi
./gradlew :desktopApp:packageDeb
```

The packaging configuration is in the `gainful.desktop.application` convention plugin, with the
desktop packaging helpers under `build-logic/convention/src/main/kotlin/com/yoke/gainful/desktop`.
macOS injects localized
`InfoPlist.strings` and re-signs the app before packaging; Linux localizes the generated
`.desktop` file after `packageDeb`.

macOS and Linux use the localized display names `盈迹` and `Gainful`. Windows keeps `Gainful`
as its exe, MSI, default install-directory, and uninstall-entry name; its installed desktop
shortcut, Start menu group, and Start menu shortcut follow the system language (`盈迹` on
Chinese systems, `Gainful` otherwise). The in-app title still follows the system language. The
macOS bundle keeps English as its development region, so locales without a Chinese or English
localization fall back to English for OS metadata.

## Signing secrets

The release workflow is in `.github/workflows/release.yml`. Desktop signing is optional: tag
releases sign macOS and Windows packages when the corresponding secrets are configured, and still
publish unsigned packages when they are not. Android tag releases continue to require the Android
signing secrets. `workflow_dispatch` builds artifacts but skips the GitHub Release.

### Android

| Secret | Purpose |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded release keystore |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Release key alias |
| `RELEASE_KEY_PASSWORD` | Release key password |

Tag releases require these secrets. `workflow_dispatch` without them builds an unsigned APK.

### macOS

| Secret | Purpose |
| --- | --- |
| `MAC_SIGN_CERT_P12_BASE64` | Base64-encoded Developer ID Application certificate and key |
| `MAC_SIGN_CERT_PASSWORD` | `.p12` password |
| `MAC_SIGN_KEYCHAIN_PASSWORD` | Temporary CI keychain password |
| `MAC_SIGN_IDENTITY` | Signing identity name |
| `MAC_NOTARY_APPLE_ID` | Apple ID for notarization |
| `MAC_NOTARY_PASSWORD` | App-specific password |
| `MAC_NOTARY_TEAM_ID` | Apple Developer team ID |

When the secrets are configured, the workflow imports the certificate into a temporary keychain,
builds with `-Pcompose.desktop.mac.sign=true`, notarizes with `notarizeDmg`, and validates the app
signature and stapled DMG. Without them, it builds an unsigned DMG and skips the signature and
notarization checks.

### Windows

| Secret | Purpose |
| --- | --- |
| `WINDOWS_SIGN_CERT_PFX_BASE64` | Base64-encoded Authenticode certificate and key |
| `WINDOWS_SIGN_CERT_PASSWORD` | `.pfx` password |
| `WINDOWS_SIGN_TIMESTAMP_URL` | Optional timestamp server; defaults to DigiCert |

When the secrets are configured, the workflow locates `signtool`, signs the launcher executable
before building the MSI, signs the MSI, and verifies the MSI signature. Without them, it builds an
unsigned MSI and skips signing and verification.

### Linux

Linux releases are verified with SHA-256 checksums. GPG signing and an apt repository are
follow-ups.

## Release assets

Tag releases attach:

- `Gainful-v<version>.apk` (Android)
- `Gainful-<version>-macos-arm64.dmg`
- `Gainful-<version>-windows-x64.msi`
- `Gainful-<version>-linux-x64.deb`
- `SHA256SUMS`

The release job downloads the build artifacts, generates checksums, and creates the GitHub
Release. Release notes are generated from the tag range.

## Verification checklist

### macOS

- `plutil -p Gainful.app/Contents/Info.plist` shows `LSMinimumSystemVersion = 13.0`,
  `LSApplicationCategoryType = public.app-category.finance`, and the expected copyright.
- `Gainful.app/Contents/Resources/zh-Hans.lproj` and `en.lproj` exist; Finder, Dock, and the menu
  bar show `盈迹` or `Gainful` according to the system language.
- Signed builds pass `codesign --verify --deep --strict Gainful.app`, `spctl -a -vv Gainful.app`,
  and `xcrun stapler validate <dmg>`.
- Unsigned builds require the user to confirm the Gatekeeper warning before opening the app.
- The DMG installs by replacing an older app; data and login state survive.

### Windows

- The installer shows the install-directory page, and running the same MSI again opens the
  standard maintenance dialog instead of silently reinstalling.
- Install and verify the launcher, Start menu group and shortcut, desktop shortcut, uninstall
  entry, taskbar/Alt+Tab icon, publisher, copyright, and file description. On Chinese Windows
  the desktop shortcut and Start menu group/shortcut are named `盈迹`; English Windows keeps
  `Gainful`.
- Install a newer build over the previous one: one uninstall entry remains and local data stays
  in `%LOCALAPPDATA%\Gainful`.
- Uninstall removes the localized desktop shortcut and Start menu group/shortcut.
- `signtool verify /pa /v <msi>` succeeds when signing secrets are configured.
- Unsigned builds show the Windows SmartScreen prompt with an unknown publisher.

### Linux

- Install the deb on Ubuntu 22.04; the application menu entry, taskbar icon/grouping, category,
  maintainer, and localized `Name[zh_CN]`/`Name[en]` are present.
- `dpkg-deb -I` and `dpkg-deb -c` show the expected metadata and files.
- Upgrading with a newer deb keeps `~/.local/share/gainful`.

### All platforms

- A second launch activates the existing window instead of opening another database connection.
- Restarting the app and the machine preserves local data.
- Uninstalling the app leaves the application-data directory in place.

## Upgrade notes

Desktop builds up to 1.4.1 did not set a Windows MSI upgrade UUID. Users upgrading from those
builds may need to uninstall the old Windows package once before installing a build that includes
the stable upgrade UUID. macOS and Linux upgrades keep the same app/package identity; their local
data is migrated to the durable directory on first launch.

## Follow-ups

- Auto-update and update channels.
- File logs, crash reporting, and support bundles.
- Opting macOS token storage back into Keychain after signed builds are verified.
- Windows installer UI language and system-level localized app name.
- File associations, URL schemes, RPM/AppImage packages, and DMG branding.
- Optional GPG signing for Linux packages and a signed apt repository.

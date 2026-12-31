# Scripts

- `deploy-server-docker.sh` — server deployment script.
- `localize-deb-desktop.sh` — Linux desktop packaging helper invoked by Gradle.
- `localize-windows-shortcuts.ps1` — Windows MSI shortcut localization helper invoked by Gradle.
- `icons/` — app icon generation tooling (`generate-app-icons.py`, Node/Python dependencies).

The icon tooling installs its Node dependencies into `scripts/icons/node_modules`, which is
gitignored. Run `npm --prefix scripts/icons install` before using the icon generator. The
generator produces iOS, Android, desktop, Compose, and Web favicon assets; `--install` copies all
of them into their app modules.

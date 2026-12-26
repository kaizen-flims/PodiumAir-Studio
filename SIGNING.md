# Studio signing and updates

## One-time setup on your computer

Use a trusted computer with Python 3.9+, JDK 17 or newer, Git and the [GitHub CLI](https://cli.github.com/). Sign in to GitHub CLI as the repository administrator. Review tools/setup_signing.py before running it. On macOS or Linux use

    gh auth login --hostname github.com
    git clone https://github.com/kaizen-flims/PodiumAir-Studio.git
    cd PodiumAir-Studio
    python3 tools/setup_signing.py

On Windows use the same commands with `py -3 tools/setup_signing.py` for the last line. Skip login if already authenticated. If you already have the clone, update it with git pull --ff-only.

The script uses keytool to generate one encrypted PKCS12 store under your home directory in .podiumair-studio/signing/studio.p12. Choose a unique passphrase in your password manager. Keep an additional secure offline copy of the file. Confirm UPLOAD only after backing it up. Never send credentials in chat, commit the file or add it to release artifacts.

| GitHub setting | Kind | Purpose |
| --- | --- | --- |
| STUDIO_KEYSTORE_BASE64 | Secret | Encrypted Studio keystore |
| STUDIO_STORE_PASSWORD | Secret | Store and private key passphrase |
| STUDIO_KEY_ALIAS | Variable | studio |
| STUDIO_CERT_SHA256 | Variable | Lowercase SHA-256 of the DER certificate |

GitHub does not let you retrieve secret values. Restore the original file and passphrase for recovery. The script checks the pinned fingerprint before resuming and refuses a new identity if signing metadata or releases already exist. Never generate another key for an existing distribution. Protect write access to main and review all workflow changes before running signing jobs.

## Verify and release

Run **Verify signing or prepare release** on main with the checkbox clear. This builds both release APKs, checks their signatures, package and version and discards them. No debug signing fallback exists. For a release, increment studioCode and studioVersion in gradle.properties, run checks and choose the draft option. The draft job checks all previous GitHub releases, including drafts, for a lower version code and matching signer. Retain the metadata assets. Verify the generated notes and mark experimental builds as prereleases before manual publication.

Test on a device with a previous signed Studio release. Save a project, install the newer APK over the old build, reopen the project and verify audio and edits. Test both directions across channels with increasing codes. Never uninstall to fix a mismatch. Check application ID, version and certificate first. Installation still requires Android approval. Studio has its own key independent of Podium Air.

Both flavors share one application ID and cannot coexist. GitHub downloads use the standalone asset by default. A future Podium Air installer should select the podiumAir asset, verify its certificate against a trusted pin, present version, download size and compatibility, and hand off installation to Android.

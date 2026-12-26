"""Run locally once with Python 3.9+, JDK 17+ and an authenticated GitHub CLI."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

REPO = "kaizen-flims/PodiumAir-Studio"
ALIAS = "studio"
CERT = "STUDIO_CERT_SHA256"
SECRETS = {"STUDIO_KEYSTORE_BASE64", "STUDIO_STORE_PASSWORD"}
HOME = Path.home() / ".podiumair-studio" / "signing"
KEY = HOME / "studio.p12"


def run(*args, data=None, env=None):
    return subprocess.run(list(args), input=data, stdout=subprocess.PIPE,
                          env=env, check=True).stdout


def gh(*args, data=None):
    return run("gh", *args, "--repo", REPO, data=data,
               env={**os.environ, "GH_HOST": "github.com", "GH_PROMPT_DISABLED": "1"})


def read_variables():
    return {entry["name"]:entry["value"] for entry in json.loads(
        gh("variable", "list", "--json", "name,value"))}


def provision():
    if os.environ.get("CI") or not sys.stdin.isatty():
        sys.exit("Run interactively on your own computer, outside CI.")
    for binary in ("gh", "keytool"):
        if not shutil.which(binary):
            sys.exit("Install GitHub CLI and JDK 17 or newer. Missing " + binary)
    run("gh", "auth", "status", "--hostname", "github.com")
    repo = json.loads(run("gh", "repo", "view", "github.com/"+REPO,
                          "--json", "viewerPermission,nameWithOwner"))
    if repo["viewerPermission"] != "ADMIN" or repo["nameWithOwner"] != REPO:
        sys.exit("Sign in to the administrator account for " + REPO)
    secrets = {s["name"] for s in json.loads(gh("secret", "list", "--json", "name"))}
    variables = read_variables()
    pin = variables.get(CERT)
    if not KEY.exists() and (pin or secrets & SECRETS or json.loads(
            gh("release", "list", "--limit", "1", "--json", "tagName"))):
        sys.exit("Existing release or signing data found. Restore studio.p12 from backup first.")
    if not pin and secrets & SECRETS:
        sys.exit("Unidentified signing secrets. Check the existing certificate before setup.")
    if variables.get("STUDIO_KEY_ALIAS", ALIAS) != ALIAS:
        sys.exit("Unexpected key alias. Check the repository settings.")
    os.umask(0o077)
    HOME.mkdir(parents=True, mode=0o700, exist_ok=True)
    print("Repository", REPO)
    print("Encrypted signing backup", KEY)
    if KEY.is_symlink():
        sys.exit("Refusing a linked keystore.")
    new = not KEY.exists()
    password = getpass.getpass("New keystore passphrase (store in a password manager): " if new
                               else "Existing keystore passphrase: ")
    if new:
        if len(password)<16 or not password.isascii() or not password.isprintable() or password!=password.strip():
            sys.exit("Use at least 16 printable ASCII characters, without outer spaces.")
        if password != getpass.getpass("Repeat passphrase: "):
            sys.exit("Passphrases do not match.")
    # Keep the password out of the process command line and GitHub CLI environment.
    def keytool(*args):
        return run("keytool", *args, "-keystore", str(KEY), "-storetype", "PKCS12",
                   "-alias", ALIAS, "-storepass:env", "STUDIO_PASS",
                   env={**os.environ, "STUDIO_PASS": password})
    if new:
        keytool("-genkeypair", "-keyalg", "RSA", "-keysize", "4096", "-validity",
                "36500", "-dname", "CN=PodiumAir Studio", "-noprompt")
    fingerprint = hashlib.sha256(keytool("-exportcert")).hexdigest()
    if pin and pin.lower() != fingerprint:
        sys.exit("Certificate mismatch. No changes uploaded. Restore your original key.")
    print("Public certificate SHA-256", fingerprint)
    (HOME / "certificate.sha256").write_text(fingerprint+"\n", encoding="ascii")
    if input("Back up studio.p12 and save the passphrase separately. Type UPLOAD to continue: ") != "UPLOAD":
        sys.exit("Local backup retained. Run again to finish.")
    # Pin first so a partially completed upload can be resumed with this same key.
    for name,value in [(CERT,fingerprint), ("STUDIO_KEY_ALIAS",ALIAS)]:
        if not variables.get(name):
            gh("variable","set",name,"--body",value)
    gh("secret","set","STUDIO_KEYSTORE_BASE64", data=base64.b64encode(KEY.read_bytes()))
    gh("secret","set","STUDIO_STORE_PASSWORD", data=password.encode())
    saved = {s["name"] for s in json.loads(gh("secret","list","--json","name"))}
    verified = read_variables()
    if (not SECRETS <= saved or verified.get(CERT, "").lower()!=fingerprint
            or verified.get("STUDIO_KEY_ALIAS")!=ALIAS):
        sys.exit("Setup verification failed. Keep the backup and retry.")
    print("Signing variables and secret names verified. Run Verify signing or prepare release in GitHub Actions.")


if __name__=="__main__":
    try:
        provision()
    except subprocess.CalledProcessError:
        sys.exit("Setup stopped. Check GitHub CLI access or keytool output. Keep the original keystore.")

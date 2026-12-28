"""Sign an unsigned System APK on the owner's computer. No passwords in command arguments."""
from pathlib import Path
from subprocess import run
import hashlib
import os
import re
import shutil
import sys

def sign(apk, directory, initialize=False):
    if apk.name not in ("app-development-unsigned.apk", "app-release-unsigned.apk"):
        raise SystemExit("Choose the unsigned development or release APK from the kit.")
    directory = directory.expanduser().resolve()
    if any((parent / ".git").is_file() or (parent / ".git/HEAD").is_file() for parent in (directory, *directory.parents)):
        raise SystemExit("Choose a private key directory outside any repository.")
    os.umask(0o077)
    directory.mkdir(parents=True, exist_ok=True)
    key = directory / "System.p12"
    pin = directory / "certificate.sha256"
    sdk = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/Sdk"))
    signer = shutil.which("apksigner") or str(sdk / "build-tools/35.0.0" /
        ("apksigner.bat" if os.name == "nt" else "apksigner"))
    run([signer, "version"], check=True)
    keytool = ["keytool"]
    common = ["-alias", "system", "-keystore", str(key), "-storetype", "PKCS12"]
    if initialize:
        if key.exists() or pin.exists():
            raise SystemExit("Identity already exists. Omit --first-install.")
        run(keytool + ["-genkeypair", "-keyalg", "RSA", "-keysize", "3072", "-validity",
                       "10950", "-dname", "CN=System Private"] + common, check=True)
        cert = run(keytool + ["-exportcert"] + common, check=True,
                   stdout=-1).stdout
        pin.write_text(hashlib.sha256(cert).hexdigest() + "\n")
    if not key.is_file() or not pin.is_file():
        raise SystemExit("Restore the original signing directory. New identities cannot update prior installations.")
    output = apk.with_name(apk.name.replace("-unsigned", "-signed"))
    if output.exists():
        raise SystemExit("Signed file already exists. Use a fresh extraction.")
    run([signer, "sign", "--ks", str(key), "--ks-key-alias", "system",
         "--out", str(output), str(apk)], check=True)
    result = run([signer, "verify", "--print-certs", str(output)],
                 check=True, capture_output=True, text=True).stdout
    digests = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", result)
    if digests != [pin.read_text().strip()]:
        raise SystemExit("Signing identity mismatch. Do not install.")
    print("Verified", output, digests[0])

if __name__ == "__main__":
    if len(sys.argv) not in (3, 4) or (len(sys.argv) == 4 and sys.argv[3] != "--first-install"):
        raise SystemExit("Usage: sign_private.py APK PRIVATE_DIRECTORY [--first-install]")
    sign(Path(sys.argv[1]), Path(sys.argv[2]), len(sys.argv) == 4)

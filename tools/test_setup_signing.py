"""Exercise real keytool in a temporary directory with an in-memory GitHub substitute."""
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
import base64
import json
import secrets
import unittest
import setup_signing as setup


class SigningSetup(unittest.TestCase):
    def test_repeat_and_reject_replacement(self):
        variables, saved = {"STUDIO_KEY_ALIAS":"studio"}, {}
        def fake_gh(*args, data=None):
            group, action = args[:2]
            target = saved if group=="secret" else variables
            if action=="list":
                return json.dumps([] if group=="release" else [
                    {"name":k, "value":v if group=="variable" else None} for k,v in target.items()])
            if action=="get":
                return target[args[2]].encode()
            if action=="set":
                target[args[2]]=data if group=="secret" else args[-1]
                return b""
            raise AssertionError("Unexpected command")
        real_run = setup.run
        def local(*args, **kwargs):
            if args[0]=="gh":
                return json.dumps(dict(nameWithOwner=setup.REPO,viewerPermission="ADMIN"))
            return real_run(*args, **kwargs)
        with TemporaryDirectory() as temp:
            home=Path(temp)
            key=home/"test.p12"
            with patch.multiple(setup,HOME=home,KEY=key,run=local,gh=fake_gh), \
                    patch("sys.stdin.isatty",return_value=True), \
                    patch("getpass.getpass",return_value=secrets.token_hex(24)), \
                    patch("builtins.input",return_value="UPLOAD"), \
                    patch.dict("os.environ",{"CI":""}):
                setup.provision()
                original=key.read_bytes()
                self.assertTrue(base64.b64decode(saved["STUDIO_KEYSTORE_BASE64"])==original)
                setup.provision()
                self.assertTrue(original==key.read_bytes())
                variables[setup.CERT]="0"*64
                with self.assertRaisesRegex(SystemExit,"mismatch"):
                    setup.provision()
                key.unlink()
                with self.assertRaisesRegex(SystemExit,"Restore"):
                    setup.provision()


if __name__=="__main__":
    unittest.main()

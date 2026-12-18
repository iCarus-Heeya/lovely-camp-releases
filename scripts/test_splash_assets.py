import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import splash_assets as splash


class SplashAssetsTest(unittest.TestCase):
    def setUp(self):
        base = splash.ROOT / "build/tmp/splash-tests"
        base.mkdir(parents=True, exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(prefix="case-", dir=base)
        self.root = Path(self.temp.name).resolve()
        if not self.root.is_relative_to(base.resolve()):
            raise RuntimeError("Test directory escaped the project build directory")
        self.env = patch.dict(os.environ, {splash.KEY_ENV: "test-only-key-for-splash-assets"})
        self.env.start()
        self.source = self.root / "source"
        self.source.mkdir()
        (self.source / "one.jpg").write_bytes(b"image-one")
        (self.source / "two.png").write_bytes(b"image-two")
        self.bundle = self.root / "images.enc"
        self.manifest = self.root / "manifest.json"
        splash.pack(self.source, self.bundle, self.manifest)

    def tearDown(self):
        self.env.stop()
        self.temp.cleanup()

    def test_restore_matches_original_and_is_idempotent(self):
        destination = self.root / "restored"
        self.assertEqual(2, splash.restore(destination, self.bundle, self.manifest))
        self.assertEqual(
            {b"image-one", b"image-two"}, {p.read_bytes() for p in destination.iterdir()}
        )
        self.assertEqual(2, splash.restore(destination, self.bundle, self.manifest))
        self.assertEqual(2, len(list(destination.iterdir())))
        self.assertNotIn(b"image-one", self.bundle.read_bytes())

    def test_wrong_key_does_not_write_images(self):
        destination = self.root / "restored"
        with patch.dict(os.environ, {splash.KEY_ENV: "wrong-key"}):
            with self.assertRaises(ValueError):
                splash.restore(destination, self.bundle, self.manifest)
        self.assertFalse(destination.exists())

    def test_corrupted_bundle_is_rejected(self):
        data = bytearray(self.bundle.read_bytes())
        data[-1] ^= 1
        self.bundle.write_bytes(data)
        with self.assertRaises(ValueError):
            splash.restore(self.root / "restored", self.bundle, self.manifest)
        self.assertFalse((self.root / "restored").exists())

    def test_existing_conflicting_image_is_never_overwritten(self):
        destination = self.root / "restored"
        destination.mkdir()
        last = splash.get_manifest(self.manifest)["images"][-1]["name"]
        existing = destination / last
        existing.write_bytes(b"existing-picture")
        with self.assertRaises(ValueError):
            splash.restore(destination, self.bundle, self.manifest)
        self.assertEqual(b"existing-picture", existing.read_bytes())
        self.assertEqual([existing], list(destination.iterdir()))

    def test_apk_validation_detects_missing_or_modified_images(self):
        apk = self.root / "release.apk"
        with zipfile.ZipFile(apk, "w") as z:
            z.writestr("assets/splash/old-name.jpg", b"image-one")
            z.writestr("assets/splash/other-name.png", b"image-two")
        self.assertEqual(2, splash.verify_apk(apk, self.manifest)["verifiedImages"])
        with zipfile.ZipFile(apk, "w") as z:
            z.writestr("assets/splash/old-name.jpg", b"image-one")
        with self.assertRaises(ValueError):
            splash.verify_apk(apk, self.manifest)
        with zipfile.ZipFile(apk, "w") as z:
            z.writestr("assets/splash/old-name.jpg", b"image-one")
            z.writestr("assets/splash/other-name.png", b"modified")
        with self.assertRaises(ValueError):
            splash.verify_apk(apk, self.manifest)

    def test_unsafe_manifest_name_is_rejected(self):
        manifest = json.loads(self.manifest.read_text(encoding="utf-8"))
        manifest["images"][0]["name"] = "../other.jpg"
        self.manifest.write_text(json.dumps(manifest), encoding="utf-8")
        with self.assertRaises(ValueError):
            splash.restore(self.root / "restored", self.bundle, self.manifest)
        self.assertFalse((self.root / "restored").exists())


if __name__ == "__main__":
    unittest.main()

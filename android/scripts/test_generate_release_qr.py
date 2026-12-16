import contextlib
import importlib.util
import io
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import MagicMock, patch
import urllib.error
import xml.etree.ElementTree as ET


SPEC = importlib.util.spec_from_file_location(
    "generate_release_qr", Path(__file__).with_name("generate-release-qr.py")
)
GENERATOR = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(GENERATOR)
APK_URL = "https://github.com/SbKots/LAST-PAYCHECK/releases/download/v1.0/LAST-PAYCHECK-v1.0.apk"


class ReleaseQrTest(unittest.TestCase):
    def invoke(self, url, output):
        with patch.object(sys, "argv", ["generate-release-qr.py", url, str(output)]):
            with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
                GENERATOR.main()

    def test_available_apk_produces_svg_using_the_exact_url(self):
        response = MagicMock()
        response.__enter__.return_value.status = 200
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "qr.svg"
            with patch.object(GENERATOR.urllib.request, "urlopen", return_value=response) as request:
                self.invoke(APK_URL, output)
            self.assertEqual(APK_URL, request.call_args.args[0].full_url)
            self.assertEqual("HEAD", request.call_args.args[0].get_method())
            self.assertEqual("{http://www.w3.org/2000/svg}svg", ET.parse(output).getroot().tag)

    def test_release_pages_and_other_targets_are_rejected_before_network_access(self):
        invalid = [
            "https://github.com/SbKots/LAST-PAYCHECK/releases/tag/v1.0",
            APK_URL.replace("https://", "http://"),
            APK_URL.replace("github.com", "example.com"),
            APK_URL.replace("SbKots", "another-owner"),
            APK_URL + ".sha256",
            APK_URL + "?download=1",
            APK_URL + "#fragment",
        ]
        with tempfile.TemporaryDirectory() as directory:
            for url in invalid:
                with self.subTest(url=url), patch.object(GENERATOR.urllib.request, "urlopen") as request:
                    with self.assertRaises(SystemExit):
                        self.invoke(url, Path(directory) / "qr.svg")
                    request.assert_not_called()
            self.assertFalse((Path(directory) / "qr.svg").exists())

    def test_unavailable_apk_does_not_create_svg(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "qr.svg"
            with patch.object(
                GENERATOR.urllib.request, "urlopen", side_effect=urllib.error.URLError("offline")
            ):
                with self.assertRaises(SystemExit):
                    self.invoke(APK_URL, output)
            self.assertFalse(output.exists())


if __name__ == "__main__":
    unittest.main()

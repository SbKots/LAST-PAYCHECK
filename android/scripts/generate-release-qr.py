"""Создание QR-кода для прямого скачивания опубликованного APK LAST PAYCHECK."""
import argparse
from pathlib import Path
import re
import sys
import urllib.error
import urllib.parse
import urllib.request


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("url")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    url = urllib.parse.urlsplit(args.url)
    if (
        url.scheme != "https" or url.netloc != "github.com" or url.query or url.fragment
        or not re.fullmatch(r"/SbKots/LAST-PAYCHECK/releases/download/[^/]+/[^/]+\.apk", url.path)
    ):
        parser.error("Нужна прямая HTTPS-ссылка на APK релиза SbKots/LAST-PAYCHECK")
    try:
        request = urllib.request.Request(args.url, method="HEAD", headers={"User-Agent": "LAST-PAYCHECK-release"})
        with urllib.request.urlopen(request, timeout=30) as response:
            if response.status != 200:
                raise ValueError("Release URL is not available")
    except (urllib.error.URLError, ValueError):
        raise SystemExit("Ссылка пока недоступна: QR-код не создан")
    import qrcode
    import qrcode.image.svg
    image = qrcode.make(args.url, image_factory=qrcode.image.svg.SvgPathFillImage, border=4)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    image.save(str(args.output))
    print(f"QR-код скачивания APK: {args.output}")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    main()

"""Создание QR-кода только для доступного опубликованного релиза LAST PAYCHECK."""
import argparse
from pathlib import Path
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
    if url.scheme != "https" or url.netloc != "github.com" or not url.path.startswith("/SbKots/LAST-PAYCHECK/releases/"):
        parser.error("Нужна HTTPS-ссылка на релиз или APK в SbKots/LAST-PAYCHECK")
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
    print(f"QR-код опубликованного релиза: {args.output}")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    main()

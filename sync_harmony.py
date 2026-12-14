"""Copy the shared gallery and launcher icon into the standalone DevEco project."""
from pathlib import Path
from shutil import copyfile

ROOT = Path(__file__).resolve().parent
for filename, location in (
    ("index.html", "entry/src/main/resources/rawfile"),
    ("icon.png", "AppScope/resources/base/media"),
):
    dest = ROOT / "harmony" / location / filename
    dest.parent.mkdir(parents=True, exist_ok=True)
    copyfile(ROOT / "web" / filename, dest)
    print(dest.relative_to(ROOT))

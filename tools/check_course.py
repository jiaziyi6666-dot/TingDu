"""Verify shared course data and prebuilt audio when present."""
import hashlib
import json
from pathlib import Path
site = Path(__file__).resolve().parents[1] / "site"
book = json.loads((site / "course.json").read_text("utf-8"))
assert len(book["groups"]) == 40
assert len(book["rows"]) == len(book["clips"]) == 1000
assert len(set(row[0] for row in book["rows"])) == 1000
assert len(set(row[1].lower() for row in book["rows"])) == 1000
digests = set()
has_audio = (site/"sound").is_dir()
for n, ((sentence, link, meaning, hint), (a, b)) in enumerate(zip(book["rows"], book["clips"]),1):
    assert link.replace("‿", " ") in sentence and meaning and hint, n
    assert 0 < a[0] < b[0] and len(a[1]) == len(b[1]) == 100, n
    if has_audio:
        for suffix in "ab":
            data = (site / "sound" / f"{n}{suffix}.mp3").read_bytes()
            assert len(data) > 1024, n
            digests.add(hashlib.sha256(data).digest())
if has_audio:
    assert len(digests) == 2000
print("40 groups, 1000 sentences.", "2000 unique clips." if has_audio else "Audio check skipped (resources not prepared).")

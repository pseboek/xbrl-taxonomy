"""Validate local inline Markdown links and Python/JSON examples without executing them."""

import json
import re
import subprocess
from pathlib import Path
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
LINK = re.compile(r"\]\((?:<([^>]+)>|([^\s)]+))(?:\s+\"[^\"]*\")?\)")


def anchors(path: Path) -> set[str]:
    headings = re.findall(r"^#{1,6}\s+(.+)$", path.read_text("utf-8-sig"), re.MULTILINE)
    return {re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-") for title in headings}


def main() -> None:
    tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT)
    files = tracked.decode("utf-8").rstrip("\0").split("\0")
    docs = [name for name in files if name.endswith(".md")]
    targets = set(files)
    for name in files:
        targets.update(parent.as_posix() for parent in Path(name).parents)
    links = examples = 0
    errors = []
    for name in docs:
        doc = ROOT / name
        language = None
        for number, line in enumerate(doc.read_text("utf-8-sig").splitlines(), 1):
            if line.startswith("```"):
                if language is None:
                    language = line[3:].strip()
                    start = number
                    block = []
                else:
                    if language in ("python", "json"):
                        examples += 1
                        source = "\n".join(block)
                        try:
                            if language == "python":
                                compile(source, name, "exec")
                            else:
                                json.loads(source)
                        except (SyntaxError, json.JSONDecodeError) as error:
                            errors.append(f"{name}:{start + (error.lineno or 1)}: {error}")
                    language = None
                continue
            if language is not None:
                block.append(line)
                continue
            for bracketed, plain in LINK.findall(line):
                url = urlsplit(bracketed or plain)
                if url.scheme or url.netloc:
                    continue
                links += 1
                target = (doc.parent / unquote(url.path)).resolve() if url.path else doc
                if (not target.is_relative_to(ROOT) or not target.exists()
                        or target.relative_to(ROOT).as_posix() not in targets):
                    errors.append(f"{name}:{number}: missing or untracked target {url.path}")
                elif url.fragment and target.suffix == ".md" and unquote(url.fragment) not in anchors(target):
                    errors.append(f"{name}:{number}: missing heading #{url.fragment}")
        if language is not None:
            errors.append(f"{name}:{start}: unclosed code block")
    if errors:
        raise SystemExit("\n".join(errors))
    print(f"{len(docs)} documents, {links} local links, {examples} Python/JSON examples checked")


if __name__ == "__main__":
    main()

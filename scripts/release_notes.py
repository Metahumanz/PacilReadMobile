"""Render the current Android About screen changelog for GitHub Releases."""
from pathlib import Path
import re
import sys
from xml.etree import ElementTree


def notes(tag, resource):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise ValueError("Expected a vX.Y.Z release tag")
    prefix = "changelog_" + tag[1:].replace(".", "_") + "_"
    rows = [(item.attrib["name"], "".join(item.itertext()).strip().strip('"').strip())
            for item in ElementTree.parse(resource).findall("string")]
    titles = [key for key, _ in rows if key.endswith("_title")]
    if not titles or titles[0] != prefix + "title" or titles.count(prefix + "title") != 1:
        raise ValueError("Missing, stale or duplicate Android changelog entry")
    section = {key[len(prefix):]: value for key, value in rows if key.startswith(prefix)}
    if section["title"].split()[0] != tag:
        raise ValueError("Changelog title does not match the release tag")
    lines = []
    for key, value in section.items():
        if key in ("title", "date"):
            continue
        if value.startswith("•"):
            text = value[1:].strip()
            if not text:
                raise ValueError("Blank changelog bullet")
            lines.append("- " + text)
        elif value:
            lines.extend(["", "### " + value, ""])
    if not any(line.startswith("- ") for line in lines):
        raise ValueError("Add at least one changelog bullet")
    return "## 更新日志\n\n" + "\n".join(lines).strip()


if __name__ == "__main__":
    print(notes(sys.argv[1], Path("app/src/main/res/values/changelog.xml")))

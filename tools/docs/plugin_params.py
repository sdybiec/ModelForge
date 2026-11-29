"""The reference pages' parameter tables, generated from the plugin descriptor.

maven-plugin-plugin writes the descriptor from the goals' @Parameter annotations and Javadoc. Its enhanced copy,
modelforge-maven-plugin/target/plugin-enhanced.xml, keeps the Javadoc's <code> markup, so this reads that one.
Build it with:

    mvn -pl modelforge-maven-plugin -am process-classes -DskipTests

Then, from the repository root:

    python tools/docs/plugin_params.py           # rewrite the tables in docs/reference/
    python tools/docs/plugin_params.py --check   # exit 1 if a table is not what the descriptor gives

Each page keeps its table between "<!-- parameters:start -->" and "<!-- parameters:end -->", committed, so it
reads on GitHub too. The docs build (tools/docs/hooks.py) runs the same check.
"""

import html
import os
import re
import sys
import xml.etree.ElementTree as ET

DESCRIPTOR = "modelforge-maven-plugin/target/plugin-enhanced.xml"
BUILD_COMMAND = "mvn -pl modelforge-maven-plugin -am process-classes -DskipTests"
PAGES = {
    "generate": "docs/reference/generate.md",
    "generate-all": "docs/reference/generate-all.md",
}
START = "<!-- parameters:start -->"
END = "<!-- parameters:end -->"
_REGION = re.compile(re.escape(START) + r"\n(.*?)" + re.escape(END), re.DOTALL)

_TYPES = {
    "java.io.File": "File",
    "java.lang.String": "String",
    "java.lang.String[]": "String[]",
    "java.util.List<java.lang.String>": "List&lt;String&gt;",
    "java.util.List<java.io.File>": "List&lt;File&gt;",
    "java.util.Properties": "Properties",
}


def _markdown(description):
    """Javadoc HTML, as the descriptor carries it, to one line of Markdown for a table cell."""
    text = re.sub(r"<!--.*?-->", "", description or "", flags=re.DOTALL)
    text = re.sub(r"</?p>", " ", text)
    text = re.sub(r"<(?!/?code>)[^>]*>", "", text)  # every tag but <code>, so links keep their text
    # Code spans last: their content is still escaped (&lt;property&gt;), so the line above left it alone.
    text = re.sub(r"<code>(.*?)</code>", lambda m: "`" + html.unescape(m.group(1)) + "`", text, flags=re.DOTALL)
    text = " ".join(text.split())
    # Outside code spans, unescape entities and keep a literal pipe from ending the cell.
    parts = text.split("`")
    for i in range(0, len(parts), 2):
        parts[i] = html.unescape(parts[i])
    return "`".join(parts).replace("|", "\\|")


def table(root, goal):
    """The Markdown table of a goal's user-settable parameters, in descriptor (alphabetical) order."""
    mojo = next((m for m in root.iter("mojo") if m.findtext("goal") == goal), None)
    if mojo is None:
        raise SystemExit(f"The descriptor has no goal {goal!r}.")
    configuration = mojo.find("configuration")
    settings = {c.tag: c for c in configuration} if configuration is not None else {}
    rows = ["| Parameter | Description |", "|---|---|"]
    for parameter in mojo.find("parameters"):
        if parameter.findtext("editable") == "false":
            continue  # ${project} and the like: set by Maven, not by you
        name = parameter.findtext("name")
        setting = settings.get(name)
        prop = re.fullmatch(r"\$\{([^}]+)\}", (setting.text or "").strip()) if setting is not None else None
        default = setting.get("default-value") if setting is not None else None
        kind = parameter.findtext("type")
        # Name, type and command-line property stacked in the first column, so it stays narrow.
        about = [f"`{name}`", _TYPES.get(kind, kind)]
        if prop:
            about.append(f"`-D{prop.group(1)}`")
        description = _markdown(parameter.findtext("description"))
        if default is not None:
            description += f"<br>Default: `{default}`"
        elif parameter.findtext("required") == "true":
            description += "<br>**Required.**"
        rows.append(f"| {'<br>'.join(about)} | {description} |")
    return "\n".join(rows) + "\n"


def load(root_dir):
    """The descriptor's root element, or None if the plugin has not been built."""
    path = os.path.join(root_dir, DESCRIPTOR)
    return ET.parse(path).getroot() if os.path.isfile(path) else None


def stale_pages(root_dir, descriptor):
    """(page, goal) for each page whose table is not what the descriptor gives, or that has no table markers."""
    stale = []
    for goal, page in PAGES.items():
        with open(os.path.join(root_dir, page), encoding="utf-8") as f:
            match = _REGION.search(f.read())
        if match is None or match.group(1) != table(descriptor, goal):
            stale.append((page, goal))
    return stale


def write(root_dir, descriptor):
    for goal, page in PAGES.items():
        path = os.path.join(root_dir, page)
        with open(path, encoding="utf-8") as f:
            text = f.read()
        if not _REGION.search(text):
            raise SystemExit(f"{page} has no {START} … {END} region.")
        updated = _REGION.sub(lambda m: START + "\n" + table(descriptor, goal) + END, text)
        if updated != text:
            with open(path, "w", encoding="utf-8") as f:
                f.write(updated)
            print(f"updated {page}")


def main(argv):
    root_dir = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    descriptor = load(root_dir)
    if descriptor is None:
        raise SystemExit(f"No {DESCRIPTOR}: build it first with\n  {BUILD_COMMAND}")
    if "--check" in argv:
        stale = stale_pages(root_dir, descriptor)
        for page, goal in stale:
            print(f"{page}: the {goal} parameter table is out of date; run python tools/docs/plugin_params.py")
        return 1 if stale else 0
    write(root_dir, descriptor)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

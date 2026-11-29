"""MkDocs hooks for the ModelForge docs site.

The pages in docs/ are written to read on GitHub too: they link each other relatively, and link out of docs/ to
source files and to the top-level README, CHANGELOG and RELEASING. This hook makes the same files a site without
changing them:

* on_files adds CHANGELOG.md and RELEASING.md as generated pages, so there is one copy of each, not a site copy
  that drifts.
* on_page_markdown rewrites each relative link by the repository path it points at: into docs/ (or to a generated
  page, or to README.md, which is the home page's counterpart) it becomes a site-relative link, which MkDocs then
  validates; anywhere else in the repository it becomes a GitHub link. A link to a path that does not exist is left
  as it is, so the strict build reports it. MkDocs does not touch raw HTML (<img src=...>), so a site link there is
  resolved here, against the page's URL, and checked here: a missing target is a warning, which fails the strict
  build.
* It also checks that every ModelForge <version> a page, the README or an example project shows is the latest
  release in CHANGELOG.md, so a release cannot leave the docs telling people to use the previous one.
* The reference pages' parameter tables must be what tools/docs/plugin_params.py generates from the plugin
  descriptor. Without a built descriptor the check is skipped, unless MODELFORGE_DOCS_REQUIRE_DESCRIPTOR is set,
  as the Docs workflow sets it; then a missing descriptor fails the build too.
* A code block marked <!-- example: examples/<path>#<section> --> must match that section of the example file,
  between its "docs:start <section>" and "docs:end <section>" lines. The examples are built and tested in CI, so
  the code the docs show is code that works. The pages keep their own copy, so they still read on GitHub.
"""

import importlib.util
import logging
import os
import posixpath
import re
from urllib.parse import unquote

from mkdocs.structure.files import File

log = logging.getLogger("mkdocs.hooks.modelforge")


def _load_plugin_params():
    # A sibling module, loaded by path: MkDocs loads hooks by path too, so tools/docs is not on sys.path.
    spec = importlib.util.spec_from_file_location(
        "plugin_params", os.path.join(os.path.dirname(os.path.abspath(__file__)), "plugin_params.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


plugin_params = _load_plugin_params()

REPO_URL = "https://github.com/sdybiec/ModelForge"
BRANCH = "main"

# Site page -> repository file it is generated from.
GENERATED = {
    "getting-started/examples.md": "examples/README.md",
    "project/changelog.md": "CHANGELOG.md",
    "project/releasing.md": "RELEASING.md",
}
# Repository file -> site page a link to it goes to. README.md is not a page: the home page stands in for it.
_SITE_PAGE_FOR = {repo: site for site, repo in GENERATED.items()}
_SITE_PAGE_FOR["README.md"] = "index.md"

# Markdown links/images: [text](target) or ![alt](target "title"), and HTML src/href/srcset attributes, and the
# data-cast of a terminal recording.
_MD_LINK = re.compile(r'(\]\()(<?)([^)\s>]+)(>?)((?:\s+"[^"]*")?\))')
_HTML_ATTR = re.compile(r'(\b(?:src|href|srcset|data-cast)=")([^"]+)(")')
_FENCE = re.compile(r'^\s*(```|~~~)')

# A ModelForge artifact's <version> in a POM snippet, and the newest dated section of the changelog.
_MF_VERSION = re.compile(
    r'<artifactId>modelforge-(?:maven-plugin|core)</artifactId>\s*<version>([^<$]+)</version>')
_RELEASED = re.compile(r'^## \[(\d+\.\d+\.\d+)\] — \d{4}-\d{2}-\d{2}', re.MULTILINE)
# An example project's <modelforge.version> property: CI overrides it to build against this commit's plugin.
_MF_PROPERTY = re.compile(r'<modelforge\.version>([^<]+)</modelforge\.version>')

# A code block the docs take from an example: the marker comment, then a fenced block (possibly indented, in a tab).
_EXAMPLE_BLOCK = re.compile(
    r'^([ \t]*)<!-- example: ([^#\s]+)#([\w-]+) -->[ \t]*\n'
    r'\1(```|~~~)[^\n]*\n(.*?)\n\1\4[ \t]*$', re.MULTILINE | re.DOTALL)
_SECTION_LINE = re.compile(r'docs:(start|end) ([\w-]+)')
# Code-annotation markers the docs may add: <!-- (1)! -->, // (2)!, # (3)
_ANNOTATION = re.compile(r'\s*(?:<!--\s*\(\d+\)!?\s*-->|//\s*\(\d+\)!?|#\s*\(\d+\)!?)\s*$')


def _repo_root(config):
    return os.path.dirname(os.path.abspath(config.config_file_path))


def _check_versions(text, where, root):
    latest = _latest_release(root)
    for shown in _MF_VERSION.findall(text):
        if shown != latest:
            log.warning("%s shows ModelForge %s, but the latest release in CHANGELOG.md is %s.", where, shown, latest)


def _example_poms(root):
    for dirpath, dirnames, filenames in os.walk(os.path.join(root, "examples")):
        dirnames[:] = sorted(d for d in dirnames if d != "target" and not d.startswith("."))
        if "pom.xml" in filenames:
            yield os.path.join(dirpath, "pom.xml")


def _check_parameter_tables(root):
    descriptor = plugin_params.load(root)
    if descriptor is None:
        message = ("No %s, so the parameter tables were not checked against it. Build it with: %s"
                   % (plugin_params.DESCRIPTOR, plugin_params.BUILD_COMMAND))
        (log.warning if os.environ.get("MODELFORGE_DOCS_REQUIRE_DESCRIPTOR") else log.info)(message)
        return
    for page, goal in plugin_params.stale_pages(root, descriptor):
        log.warning("%s: the %s parameter table is not what the plugin descriptor gives. Regenerate it with: "
                    "python tools/docs/plugin_params.py", page, goal)


def on_files(files, config):
    root = _repo_root(config)
    _check_parameter_tables(root)
    with open(os.path.join(root, "README.md"), encoding="utf-8") as f:
        _check_versions(f.read(), "README.md", root)
    latest = _latest_release(root)
    for pom in _example_poms(root):
        with open(pom, encoding="utf-8") as f:
            for shown in _MF_PROPERTY.findall(f.read()):
                if shown != latest:
                    log.warning("%s sets modelforge.version %s, but the latest release in CHANGELOG.md is %s.",
                                os.path.relpath(pom, root), shown, latest)
    for site_path, repo_path in GENERATED.items():
        with open(os.path.join(root, repo_path), encoding="utf-8") as f:
            files.append(File.generated(config, site_path, content=f.read()))
    return files


def _latest_release(root):
    with open(os.path.join(root, "CHANGELOG.md"), encoding="utf-8") as f:
        match = _RELEASED.search(f.read())
    return match.group(1) if match else None


def _is_bare_dir(root, repo_path):
    """A directory with no index page: GitHub shows it as a file listing, the site has nothing to show."""
    full = os.path.join(root, repo_path)
    return os.path.isdir(full) and not any(
        os.path.isfile(os.path.join(full, name)) for name in ("index.md", "README.md"))


def _rewrite(target, page_repo_path, page_site_path, root, html_page=None, files=None):
    if re.match(r'^[a-zA-Z][a-zA-Z0-9+.-]*:', target) or target.startswith(("#", "/")):
        return target  # absolute URL, mailto:, in-page anchor, or site-absolute: not ours to touch
    path, sep, fragment = target.partition("#")
    if not path:
        return target
    repo_target = posixpath.normpath(posixpath.join(posixpath.dirname(page_repo_path), unquote(path)))
    suffix = sep + fragment

    if repo_target in _SITE_PAGE_FOR:
        site_target = _SITE_PAGE_FOR[repo_target]
    elif (repo_target == "docs" or repo_target.startswith("docs/")) and not _is_bare_dir(root, repo_target):
        site_target = repo_target[len("docs/"):] or "."
    else:
        full = os.path.join(root, repo_target)
        if not os.path.exists(full):
            return target  # broken in the repository too: leave it for the strict build to report
        kind = "tree" if os.path.isdir(full) else "blob"
        return f"{REPO_URL}/{kind}/{BRANCH}/{repo_target}{suffix}"

    if html_page is not None:
        return _html_url(site_target, html_page, files, target) + suffix

    rel = posixpath.relpath(site_target, posixpath.dirname(page_site_path) or ".")
    if path.endswith("/") and not rel.endswith("/") and not site_target.endswith(".md"):
        rel += "/"
    return rel + suffix


def _html_url(site_target, page, files, original):
    """URL of site_target relative to page's URL: what a browser resolves raw HTML against."""
    site_target = posixpath.normpath(site_target)
    file = files.get_file_from_path(site_target) or files.get_file_from_path(posixpath.join(site_target, "index.md"))
    if file is None:
        log.warning("Doc file '%s' contains an HTML link '%s' to '%s', which is not in the site.",
                    page.file.src_uri, original, site_target)
        return original
    # A browser resolves against the page URL's directory: "use-cases/" is one, the home page "" is the root.
    base = page.url if page.url.endswith("/") else posixpath.dirname(page.url)
    rel = posixpath.relpath(file.url.rstrip("/") or ".", base.rstrip("/") or ".")
    return rel + "/" if file.url.endswith("/") or not file.url else rel


def _section(root, path, name):
    """The lines between "docs:start name" and "docs:end name" in an example file, or None if it has none."""
    full = os.path.join(root, path)
    if not os.path.isfile(full):
        return None
    with open(full, encoding="utf-8") as f:
        text = f.read()
    lines, inside = [], False
    for line in text.split("\n"):
        marker = _SECTION_LINE.search(line)
        if marker and marker.group(2) == name:
            if marker.group(1) == "end":
                break
            inside = True
            continue
        if inside and not _SECTION_LINE.search(line):  # nested sections' marker lines are not code
            lines.append(line)
    if not inside:
        return None
    section = "\n".join(lines)
    match = _MF_PROPERTY.search(text)
    if match:  # the docs show the released version the property names
        section = section.replace("${modelforge.version}", match.group(1))
    return section


def _normalized(code):
    lines = [_ANNOTATION.sub("", line).rstrip() for line in code.split("\n")]
    while lines and not lines[0]:
        lines.pop(0)
    while lines and not lines[-1]:
        lines.pop()
    indents = [len(line) - len(line.lstrip()) for line in lines if line.strip()]
    cut = min(indents) if indents else 0
    return "\n".join(line[cut:] for line in lines)


def _check_examples(markdown, site_path, root):
    for match in _EXAMPLE_BLOCK.finditer(markdown):
        path, name, block = match.group(2), match.group(3), match.group(5)
        section = _section(root, path, name)
        if section is None:
            log.warning("Doc file '%s' takes code from %s#%s, which has no such section.", site_path, path, name)
        elif _normalized(block) != _normalized(section):
            log.warning("Doc file '%s': the code block marked %s#%s differs from the example. Copy the section "
                        "from the example (with ${modelforge.version} as the released version).",
                        site_path, path, name)


def on_page_markdown(markdown, page, config, files):
    root = _repo_root(config)
    site_path = page.file.src_uri
    repo_path = GENERATED.get(site_path, "docs/" + site_path)
    if site_path in GENERATED:
        page.edit_url = f"{REPO_URL}/edit/{BRANCH}/{repo_path}"  # edit_uri points into docs/, where these are not

    if site_path not in GENERATED:  # the changelog and RELEASING name old versions on purpose
        _check_versions(markdown, f"Doc file '{site_path}'", root)
    _check_examples(markdown, site_path, root)

    out, in_fence = [], False
    for line in markdown.split("\n"):
        if _FENCE.match(line):
            in_fence = not in_fence
        if not in_fence:
            line = _MD_LINK.sub(lambda m: m.group(1) + m.group(2)
                                + _rewrite(m.group(3), repo_path, site_path, root) + m.group(4) + m.group(5), line)
            line = _HTML_ATTR.sub(lambda m: m.group(1) + _rewrite(m.group(2), repo_path, site_path, root, page, files)
                                  + m.group(3), line)
        out.append(line)
    return "\n".join(out)

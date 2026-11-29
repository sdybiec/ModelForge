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
* It also checks that every ModelForge <version> a page, or the README, shows is the latest release in
  CHANGELOG.md, so a release cannot leave the docs telling people to use the previous one.
"""

import logging
import os
import posixpath
import re
from urllib.parse import unquote

from mkdocs.structure.files import File

log = logging.getLogger("mkdocs.hooks.modelforge")

REPO_URL = "https://github.com/sdybiec/ModelForge"
BRANCH = "main"

# Site page -> repository file it is generated from.
GENERATED = {
    "project/changelog.md": "CHANGELOG.md",
    "project/releasing.md": "RELEASING.md",
}
# Repository file -> site page a link to it goes to. README.md is not a page: the home page stands in for it.
_SITE_PAGE_FOR = {repo: site for site, repo in GENERATED.items()}
_SITE_PAGE_FOR["README.md"] = "index.md"

# Markdown links/images: [text](target) or ![alt](target "title"), and HTML src/href/srcset attributes.
_MD_LINK = re.compile(r'(\]\()(<?)([^)\s>]+)(>?)((?:\s+"[^"]*")?\))')
_HTML_ATTR = re.compile(r'(\b(?:src|href|srcset)=")([^"]+)(")')
_FENCE = re.compile(r'^\s*(```|~~~)')

# A ModelForge artifact's <version> in a POM snippet, and the newest dated section of the changelog.
_MF_VERSION = re.compile(
    r'<artifactId>modelforge-(?:maven-plugin|core)</artifactId>\s*<version>([^<$]+)</version>')
_RELEASED = re.compile(r'^## \[(\d+\.\d+\.\d+)\] — \d{4}-\d{2}-\d{2}', re.MULTILINE)


def _repo_root(config):
    return os.path.dirname(os.path.abspath(config.config_file_path))


def _check_versions(text, where, root):
    latest = _latest_release(root)
    for shown in _MF_VERSION.findall(text):
        if shown != latest:
            log.warning("%s shows ModelForge %s, but the latest release in CHANGELOG.md is %s.", where, shown, latest)


def on_files(files, config):
    root = _repo_root(config)
    with open(os.path.join(root, "README.md"), encoding="utf-8") as f:
        _check_versions(f.read(), "README.md", root)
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


def on_page_markdown(markdown, page, config, files):
    root = _repo_root(config)
    site_path = page.file.src_uri
    repo_path = GENERATED.get(site_path, "docs/" + site_path)
    if site_path in GENERATED:
        page.edit_url = f"{REPO_URL}/edit/{BRANCH}/{repo_path}"  # edit_uri points into docs/, where these are not

    if site_path not in GENERATED:  # the changelog and RELEASING name old versions on purpose
        _check_versions(markdown, f"Doc file '{site_path}'", root)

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

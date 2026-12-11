#!/usr/bin/env python3
#
# Copyright 2026 LIFS Consortium members.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""Updates the landing page of the jmzTab-m site on the gh-pages branch.

The landing page (index.html) lists the released versions of jmzTab-m with
their date, their documentation (the folder <version>/ of the site, if there
is one) and their Zenodo DOI. The list is kept in releases.json next to it:

    [{"version": "1.0.6", "date": "2021-01-02", "doi": "10.5281/zenodo.4411513"}, ...]

Usage (from .github/workflows/site.yml, or by hand in a gh-pages checkout):

    update-landing-page.py --site gh-pages [--version 2.1.0 --date 2026-12-10]
        [--rewrite-copyright] [--no-zenodo]

--version/--date add a release or update its date. The DOIs of releases that
have none yet are looked up at Zenodo, where the GitHub integration archives
each GitHub release under its tag name (release-<version>); the DOI of a new
release appears there a few minutes after the release. A failed lookup is
reported and changes nothing.

--rewrite-copyright sets the copyright line in the footers of all pages of the
site to the current year and the holder "LIFS Consortium members". The
copyright headers of source files shown in the javadoc are not changed.
"""

import argparse
import datetime
import html
import json
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

HOLDER = "LIFS Consortium members"
HOLDER_URL = "https://lifs-tools.org"
REPOSITORY = "https://github.com/lifs-tools/jmzTab-m"
# a record of jmzTab-m at Zenodo; its versions are all releases (concept DOI 10.5281/zenodo.3361472)
ZENODO_RECORD = "4411513"
CONCEPT_DOI = "10.5281/zenodo.3361472"
VERSION = re.compile(r"^\d+(\.\d+)*$")

# the footers of the pages of earlier releases, e.g.
#   Copyright &copy;2020\n<a href="https://www.isas.de">...</a>.\nAll rights reserved.   (Maven site)
#   Copyright &#169; 2018&#x2013;2021 <a href="...">...</a>. All rights reserved.       (javadoc)
#   ©      2026\n<a href="...">...</a>                                                  (Maven site, fluido 2)
COPYRIGHT_LINE = re.compile(
    r"(?:Copyright\s*)?(?:&copy;|&#169;|©)\s*\d{4}(?:\s*(?:&#x2013;|&#8211;|&ndash;|–|-)\s*\d{4})?"
    r"\s*<a href=\"[^\"]*\">[^<]*</a>(?:\.\s*All rights reserved\.)?")


def version_key(version):
    return tuple(int(part) for part in version.split("."))


def load_releases(site):
    path = site / "releases.json"
    if not path.exists():
        return []
    releases = json.loads(path.read_text(encoding="utf-8"))
    for release in releases:
        if not VERSION.match(release.get("version", "")):
            raise SystemExit(f"releases.json: invalid version {release!r}")
    return releases


def save_releases(site, releases):
    releases.sort(key=lambda r: version_key(r["version"]), reverse=True)
    (site / "releases.json").write_text(
        json.dumps(releases, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def add_release(releases, version, date):
    for release in releases:
        if release["version"] == version:
            release["date"] = date
            return
    releases.append({"version": version, "date": date})


def zenodo_dois(record):
    """Maps a release version to the DOI of its Zenodo record."""
    dois = {}
    page = 1
    while True:
        url = (f"https://zenodo.org/api/records/{record}/versions"
               f"?size=25&allversions=true&page={page}")
        request = urllib.request.Request(url, headers={
            "Accept": "application/json", "User-Agent": "jmztabm-site-update"})
        with urllib.request.urlopen(request, timeout=30) as response:
            hits = json.load(response)["hits"]
        for hit in hits["hits"]:
            tag = hit.get("metadata", {}).get("version") or ""
            if tag.startswith("release-") and hit.get("doi"):
                dois[tag[len("release-"):]] = hit["doi"]
        if page * 25 >= hits.get("total", 0) or not hits["hits"]:
            return dois
        page += 1


def add_dois(releases, record):
    missing = [r for r in releases if not r.get("doi")]
    if not missing:
        return
    try:
        dois = zenodo_dois(record)
    except (urllib.error.URLError, TimeoutError, KeyError, ValueError) as e:
        print(f"Zenodo lookup failed, DOIs unchanged: {e}", file=sys.stderr)
        return
    for release in missing:
        if release["version"] in dois:
            release["doi"] = dois[release["version"]]
        else:
            print(f"No Zenodo DOI for {release['version']} yet", file=sys.stderr)


def long_date(iso):
    date = datetime.date.fromisoformat(iso)
    day = date.day
    suffix = "th" if 11 <= day % 100 <= 13 else {1: "st", 2: "nd", 3: "rd"}.get(day % 10, "th")
    return f"{date:%B} {day}{suffix}, {date.year}"


def row(site, release):
    version = release["version"]
    esc = html.escape
    if (site / version / "index.html").exists():
        docs = f'<a href="./{esc(version)}/index.html">Documentation</a>'
    else:
        docs = "&#x2013;"
    notes = f'<a href="{REPOSITORY}/releases/tag/release-{esc(version)}">Release notes</a>'
    if release.get("doi"):
        doi = esc(release["doi"])
        zenodo = (f'<a href="https://doi.org/{doi}"><img src="https://zenodo.org/badge/DOI/{doi}.svg"'
                  f' alt="DOI {doi}"></a>')
    else:
        zenodo = "&#x2013;"
    return (f"        <tr>\n          <td>{esc(version)}</td>\n"
            f"          <td>{esc(long_date(release['date']))}</td>\n"
            f"          <td>{docs}</td>\n          <td>{notes}</td>\n          <td>{zenodo}</td>\n        </tr>\n")


def landing_page(site, releases, year):
    rows = "".join(row(site, r) for r in releases)
    latest = releases[0]["version"] if releases else "&#x2013;"
    return f"""<!DOCTYPE html>
<!-- Generated by scripts/site/update-landing-page.py from releases.json: do not edit by hand. -->
<html lang="en">
  <head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>jmzTab-m &#x2013; mzTab-M reference implementation</title>
    <style>
      body {{ font-family: -apple-system, "Segoe UI", Helvetica, Arial, sans-serif; color: #24292f;
             max-width: 60rem; margin: 0 auto; padding: 0 1.5rem; line-height: 1.5; }}
      header {{ border-bottom: 1px solid #d0d7de; padding: 1.5rem 0 0.5rem; }}
      header h1 {{ margin: 0; font-size: 1.8rem; }}
      header p {{ margin: 0.25rem 0 0; color: #57606a; }}
      table {{ border-collapse: collapse; width: 100%; margin: 1rem 0 2rem; }}
      th, td {{ text-align: left; padding: 0.4rem 0.75rem; border-bottom: 1px solid #d0d7de; }}
      tbody tr:nth-child(odd) {{ background: #f6f8fa; }}
      td img {{ vertical-align: middle; }}
      a {{ color: #0969da; }}
      footer {{ border-top: 1px solid #d0d7de; padding: 1rem 0 2rem; color: #57606a; font-size: 0.9rem; }}
    </style>
  </head>
  <body>
    <header>
      <h1>jmzTab-m</h1>
      <p>Reader, writer and validator reference implementation of mzTab-M for metabolomics. Latest release: {latest}.</p>
    </header>
    <main>
      <p>This is the reader, writer and validator reference implementation for the
        <a href="https://github.com/HUPO-PSI/mzTab-M">mzTab-M format for metabolomics</a>.
        The source code, the command line validator and its documentation are on
        <a href="{REPOSITORY}">GitHub</a>; the <a href="https://github.com/lifs-tools/jmzTab-m-webapp">mzTab-M web
        application</a> validates files online.</p>
      <h2>Releases</h2>
      <p>The releases of jmzTab-m and their project documentation. All releases are archived at Zenodo,
        <a href="https://doi.org/{CONCEPT_DOI}">doi:{CONCEPT_DOI}</a>.</p>
      <table>
        <thead>
          <tr><th>Version</th><th>Released</th><th>Documentation</th><th>Release notes</th><th>Zenodo</th></tr>
        </thead>
        <tbody>
{rows}        </tbody>
      </table>
    </main>
    <footer>
      Copyright &#169; {year} <a href="{HOLDER_URL}">{HOLDER}</a>. All rights reserved.
    </footer>
  </body>
</html>
"""


def rewrite_copyright(site, year):
    new = f'Copyright &#169; {year} <a href="{HOLDER_URL}">{HOLDER}</a>. All rights reserved.'
    changed = 0
    for page in site.rglob("*.html"):
        # rglob also matches folders, e.g. the JaCoCo report of package org.lifstools.mztab2.html
        if ".git" in page.parts or not page.is_file():
            continue
        text = page.read_text(encoding="utf-8", errors="surrogateescape")
        updated = COPYRIGHT_LINE.sub(new, text)
        if updated != text:
            page.write_text(updated, encoding="utf-8", errors="surrogateescape")
            changed += 1
    print(f"Copyright updated in {changed} pages")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--site", type=Path, required=True, help="the gh-pages checkout")
    parser.add_argument("--version", help="the version of a release to add, e.g. 2.1.0")
    parser.add_argument("--date", help="the date of that release, YYYY-MM-DD")
    parser.add_argument("--rewrite-copyright", action="store_true",
                        help="set the copyright in the footers of all pages")
    parser.add_argument("--no-zenodo", action="store_true", help="do not look up DOIs")
    parser.add_argument("--zenodo-record", default=ZENODO_RECORD)
    parser.add_argument("--year", type=int, default=datetime.date.today().year)
    args = parser.parse_args()

    if not (args.site / "index.html").exists() and not (args.site / "releases.json").exists():
        raise SystemExit(f"{args.site} is not a checkout of gh-pages")
    releases = load_releases(args.site)
    if args.version:
        if not VERSION.match(args.version) or not args.date:
            raise SystemExit("--version needs a version like 2.1.0 and --date YYYY-MM-DD")
        datetime.date.fromisoformat(args.date)
        add_release(releases, args.version, args.date)
    if not args.no_zenodo:
        add_dois(releases, args.zenodo_record)
    save_releases(args.site, releases)
    if args.rewrite_copyright:
        rewrite_copyright(args.site, args.year)
    # after the copyright, so that the landing page keeps its own footer
    (args.site / "index.html").write_text(landing_page(args.site, releases, args.year),
                                          encoding="utf-8")
    print(f"index.html lists {len(releases)} releases")


if __name__ == "__main__":
    main()

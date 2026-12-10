#!/usr/bin/env python3
"""Adapts the Maven site setup of an earlier release to the current toolchain.

The workflow .github/workflows/site.yml builds the documentation from the
source of a release tag. Releases tagged before the site was published by that
workflow (up to 1.0.8) cannot build their site with maven-site-plugin 3.22
(Doxia 2) as they are:

- the site plugin has the Doxia 1 parser module of asciidoctor-maven-plugin
  1.x as its dependency: the site fails with "Unable to provision" (a
  NoSuchMethodError in AsciidoctorDoxiaParserModule);
- the project has no distributionManagement/site, which site:stage needs;
- the Fluido skin 1.x leaves ${currentYear} unresolved in the footer;
- the copyright holder in the footers (the project's organization) is not yet
  the LIFS Consortium members;
- the "mzTab-M" link of site.xml points to the old https://github.com/HUPO-PSI/mzTab
  instead of the specification's page.

The workflow also passes -DrelativizeSiteLinks=false: the site plugin would
otherwise make the absolute links of site.xml on github.com, the host of the
project url, relative, which breaks them on lifs-tools.github.io.

This script changes the files of the checked-out tag (never committed) to the
setup of the current branches. A release that already has it is left as it is.

Usage: adapt-site-build.py --source <checkout of the tag>
"""

import argparse
import pathlib
import re
import sys

PARSER_MODULE = """<dependency>
                        <groupId>org.asciidoctor</groupId>
                        <artifactId>asciidoctor-parser-doxia-module</artifactId>
                        <version>3.2.0</version>
                    </dependency>"""

SITE_URL = "https://lifs-tools.github.io/jmzTab-m/${project.version}/"

DISTRIBUTION_MANAGEMENT = """
    <distributionManagement>
        <site>
            <id>gh-pages</id>
            <url>%s</url>
        </site>
    </distributionManagement>""" % SITE_URL

FLUIDO_VERSION = "2.1.0"

ORGANIZATION = """<organization>
        <name>LIFS Consortium members</name>
        <url>https://lifs-tools.org</url>
    </organization>"""

# a <dependency> element on asciidoctor-maven-plugin (the Doxia 1 parser module)
OLD_PARSER_DEPENDENCY = re.compile(
    r"<dependency>(?:(?!</dependency>).)*?"
    r"<artifactId>asciidoctor-maven-plugin</artifactId>"
    r"(?:(?!</dependency>).)*?</dependency>",
    re.DOTALL,
)

# the elements of the root project: those of the profiles are indented further
TOP_DISTRIBUTION_MANAGEMENT = re.compile(r"^    <distributionManagement>", re.MULTILINE)
END_OF_SCM = re.compile(r"^    </scm>\n", re.MULTILINE)
TOP_ORGANIZATION = re.compile(r"^    <organization>.*?</organization>", re.MULTILINE | re.DOTALL)

MZTAB_M_LINK = ("https://github.com/HUPO-PSI/mzTab\"", "https://hupo-psi.github.io/mzTab-M\"")

FLUIDO_SKIN = re.compile(
    r"(<artifactId>maven-fluido-skin</artifactId>\s*<version>)1\.[^<]*(</version>)"
)


def adapt_pom(pom: pathlib.Path) -> list:
    text = pom.read_text(encoding="utf-8")
    changes = []
    text, count = OLD_PARSER_DEPENDENCY.subn(PARSER_MODULE, text)
    if count:
        changes.append("site plugin: asciidoctor-maven-plugin -> asciidoctor-parser-doxia-module 3.2.0")
    match = TOP_ORGANIZATION.search(text)
    if match and match.group(0) != "    " + ORGANIZATION:
        text = text[:match.start()] + "    " + ORGANIZATION + text[match.end():]
        changes.append("organization: LIFS Consortium members")
    if not TOP_DISTRIBUTION_MANAGEMENT.search(text):
        match = END_OF_SCM.search(text)
        if not match:
            raise SystemExit(f"{pom}: no </scm> to add distributionManagement after")
        text = text[:match.end()] + DISTRIBUTION_MANAGEMENT.lstrip("\n") + "\n" + text[match.end():]
        changes.append("distributionManagement/site: " + SITE_URL)
    if changes:
        pom.write_text(text, encoding="utf-8")
    return changes


def adapt_site_descriptors(source: pathlib.Path) -> list:
    changes = []
    for site_xml in sorted(source.glob("**/src/site/site.xml")):
        original = site_xml.read_text(encoding="utf-8")
        text, count = FLUIDO_SKIN.subn(r"\g<1>" + FLUIDO_VERSION + r"\g<2>", original)
        if count:
            changes.append(f"{site_xml.relative_to(source)}: maven-fluido-skin {FLUIDO_VERSION}")
        if MZTAB_M_LINK[0] in text:
            text = text.replace(*MZTAB_M_LINK)
            changes.append(f"{site_xml.relative_to(source)}: mzTab-M link {MZTAB_M_LINK[1][:-1]}")
        if text != original:
            site_xml.write_text(text, encoding="utf-8")
    return changes


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--source", required=True, type=pathlib.Path,
                        help="the checkout of the release tag")
    args = parser.parse_args(argv)
    pom = args.source / "pom.xml"
    if not pom.is_file():
        raise SystemExit(f"{pom}: not found")
    changes = adapt_pom(pom) + adapt_site_descriptors(args.source)
    if changes:
        print("Adapted the site build of the release:")
        for change in changes:
            print("  " + change)
    else:
        print("The site build of the release needs no changes.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

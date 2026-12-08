/*
 * Copyright 2026 LIFS Tools Consortium.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
// Builds the viewer bundle and copies Plotly verbatim (not through esbuild). The bundle carries a
// /*! … */ banner with the SmilesDrawer and chroma-js licence texts, which are also copied next to it.
// The installed npm package is the single source of truth for the Plotly
// version; it is written to plotly-version.txt next to plotly.min.js.
import { build } from "esbuild";
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = dirname(fileURLToPath(import.meta.url));
const out = join(root, "target/classes/org/lifstools/mztab2/html");
const plotlyDir = join(root, "node_modules/plotly.js-cartesian-dist-min");

// the version of the installed package, i.e. of the file that is copied below
const plotlyVersion = JSON.parse(readFileSync(join(plotlyDir, "package.json"), "utf8")).version;
if (typeof plotlyVersion !== "string" || plotlyVersion === "") {
  throw new Error("Cannot determine the installed plotly.js-cartesian-dist-min version");
}

// licence texts of the bundled SmilesDrawer and its dependency chroma-js
const sdDir = join(root, "node_modules/smiles-drawer");
const chromaDir = join(root, "node_modules/chroma-js");
const sdVersion = JSON.parse(readFileSync(join(sdDir, "package.json"), "utf8")).version;
if (typeof sdVersion !== "string" || sdVersion === "") {
  throw new Error("Cannot determine the installed smiles-drawer version");
}
const sdLicense = readFileSync(join(sdDir, "LICENSE.md"), "utf8").trim();
const chromaLicense = readFileSync(join(chromaDir, "LICENSE"), "utf8").trim();
for (const [name, text] of [["smiles-drawer", sdLicense], ["chroma-js", chromaLicense]]) {
  if (text.includes("*/") || /<\/script/i.test(text)) {
    throw new Error(name + " licence text contains */ or </script and cannot be embedded in the banner");
  }
}
const banner = "/*! SmilesDrawer " + sdVersion + " \u2014 MIT\n" + sdLicense + "\n\nchroma-js \u2014 " + chromaLicense + "\n*/";

mkdirSync(out, { recursive: true });

await build({
  entryPoints: { viewer: join(root, "src/main/ts/main.ts") },
  outdir: out,
  bundle: true,
  format: "iife",
  minify: true,
  target: "es2020",
  legalComments: "eof",
  banner: { js: banner },
  logLevel: "info",
});

copyFileSync(join(plotlyDir, "plotly-cartesian.min.js"), join(out, "plotly.min.js"));
copyFileSync(join(plotlyDir, "LICENSE"), join(out, "PLOTLY-LICENSE.txt"));
writeFileSync(join(out, "SMILESDRAWER-LICENSE.txt"), sdLicense + "\n");
writeFileSync(join(out, "CHROMA-LICENSE.txt"), chromaLicense + "\n");
writeFileSync(join(out, "plotly-version.txt"), plotlyVersion + "\n");
writeFileSync(join(out, "smilesdrawer-version.txt"), sdVersion + "\n");

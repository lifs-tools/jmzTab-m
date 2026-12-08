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
// Builds the viewer bundle and copies Plotly verbatim (not through esbuild).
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

mkdirSync(out, { recursive: true });

await build({
  entryPoints: { viewer: join(root, "src/main/ts/main.ts") },
  outdir: out,
  bundle: true,
  format: "iife",
  minify: true,
  target: "es2020",
  legalComments: "eof",
  logLevel: "info",
});

copyFileSync(join(plotlyDir, "plotly-cartesian.min.js"), join(out, "plotly.min.js"));
copyFileSync(join(plotlyDir, "LICENSE"), join(out, "PLOTLY-LICENSE.txt"));
writeFileSync(join(out, "plotly-version.txt"), plotlyVersion + "\n");

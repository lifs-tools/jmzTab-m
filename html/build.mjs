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
// package.json is the single source of truth for the Plotly version; the
// build fails if html-report.properties disagrees.
import { build } from "esbuild";
import { copyFileSync, mkdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = dirname(fileURLToPath(import.meta.url));
const out = join(root, "target/classes/org/lifstools/mztab2/html");
const plotlyDir = join(root, "node_modules/plotly.js-cartesian-dist-min");

const pkg = JSON.parse(readFileSync(join(root, "package.json"), "utf8"));
const plotlyVersion = pkg.dependencies["plotly.js-cartesian-dist-min"];
const props = readFileSync(
  join(root, "src/main/resources/org/lifstools/mztab2/html/html-report.properties"),
  "utf8",
);
const declared = /^plotly\.version=(.*)$/m.exec(props)?.[1]?.trim();
if (declared !== plotlyVersion) {
  throw new Error(
    `html-report.properties plotly.version=${declared} does not match package.json ${plotlyVersion}`,
  );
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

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
import { existsSync, readFileSync } from "node:fs";
import type { ReportData } from "../../../main/ts/data/types";

// vitest runs with the html module as working directory.
export const FIXTURE_DIR = "src/test/ts/fixtures";
export const LARGE_FIXTURE = "target/test-fixtures/mouseliver-2.1.json";

export function loadFixturePath(path: string): ReportData {
  return JSON.parse(readFileSync(path, "utf8")) as ReportData;
}

export function loadFixture(name: string): ReportData {
  return loadFixturePath(`${FIXTURE_DIR}/${name}`);
}

export function fixtureExists(path: string): boolean {
  return existsSync(path);
}

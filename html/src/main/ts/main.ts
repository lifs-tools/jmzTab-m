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
import "./style.css";
import { renderSme } from "./ui/detail-sme";
import { renderSmf } from "./ui/detail-smf";
import { renderSml } from "./ui/detail-sml";
import { renderMetadata } from "./ui/metadata";
import { renderOverview } from "./ui/overview";
import { mountApp, setDetailRenderers } from "./ui/shell";

setDetailRenderers({ overview: renderOverview, metadata: renderMetadata, sml: renderSml, smf: renderSmf, sme: renderSme });
mountApp(document.getElementById("app")!, JSON.parse(document.getElementById("mztab-data")!.textContent!));

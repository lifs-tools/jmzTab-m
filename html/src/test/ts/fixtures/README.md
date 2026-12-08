# Viewer test fixtures

Each `*.json` file is a full report data block
`{"report_info":{...},"mztab":<CLI --toJson output>,"messages":[]}`, compacted. `report_info`
values are plausible placeholders. All sources are in `test-utils/src/main/resources/metabolomics/`
unless noted. Regenerate with `java -jar <cli.jar> -c <source> --toJson` run in a scratch directory
(it writes `<source file name>.json` into the current directory), then wrap it as above.

| Fixture | Source | CLI |
|---|---|---|
| `lipidomics-2.1.json` | `lipidomics-example.mzTab` | master (2.1.0-SNAPSHOT) `cli/target/jmztabm-cli-2.1.0-SNAPSHOT.jar` |
| `svgroup-2.1.json` | `study-variable-group.mztab` (study variables nested in groups) | master |
| `smf-only-2.1.json` | `xcms-msio-0.0.11-MTBLS4381-onlySMF-trimmed.mztab` | master |
| `minimal-2.0.json` | `minimal-m-2.0.mztab` | 1.0.x (1.0.9-SNAPSHOT) `cli/target/jmztabm-cli-1.0.9-SNAPSHOT.jar` |
| `factors-2.0.json` | `factors-2.0.mztab` (this directory) | 1.0.x |

`factors-2.0.mztab` is `minimal-m-2.0.mztab` plus the line
`MTD<TAB>study_variable[1]-factors<TAB>[,,rapamycin dose,0.5mg]` (no 1.0.x example declares factors).

Notes:
- The CLI's JSON has camelCase top-level keys (`smallMoleculeSummary`, ...) and snake_case inside rows.
- No CLI run reported validation errors. `smf-only-2.1` produced one warning (M+S+F combination
  tolerated but discouraged) and one info message. The other runs emitted only informational messages.
- `smf-only-2.1` still contains one placeholder SML row without any SMF link (25 SMF rows).
- `minimal-2.0` has metadata only; it has no SML/SMF/SME rows.
- The large-file fixture (`MouseLiver_negative.mzTab`) is not committed. Tests read it from
  `html/target/test-fixtures/mouseliver-2.1.json` (same wrapping, master CLI) and skip when absent.

Regenerating the large fixture (from the repository root, after `./mvnw -B -q -pl cli -am package -DskipTests`):

```sh
mkdir -p html/target/test-fixtures && scratch=$(mktemp -d) && (cd "$scratch" &&
  java -jar "$OLDPWD/cli/target/jmztabm-cli-2.1.0-SNAPSHOT.jar" \
    -c "$OLDPWD/test-utils/src/main/resources/metabolomics/MouseLiver_negative.mzTab" --toJson)
jq -c --slurpfile m "$scratch/MouseLiver_negative.mzTab.json" -n \
  '{report_info:{jmztabm_version:"2.1.0-SNAPSHOT",generated:"2026-12-08T08:00:00Z",source_file:"MouseLiver_negative.mzTab",mztab_version:"2.0.0-M",plotly:"INLINE"},mztab:$m[0],messages:[]}' \
  > html/target/test-fixtures/mouseliver-2.1.json
```

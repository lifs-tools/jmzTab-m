# Vendored JSON Schema

`mzTab_2_1-M.json` is the mzTab-M 2.1 JSON Schema of the HUPO-PSI mzTab-M
specification, copied verbatim from

    https://github.com/HUPO-PSI/mzTab-M/blob/main/schema/mzTab_2_1-M.json

(retrieved 2026-12-19; the file's `$id` names its canonical location).
It is licensed under Creative Commons Attribution 4.0 International
(CC-BY 4.0), see HUPO-PSI/mzTab-M `LICENSE.txt`; attribution: HUPO-PSI
mzTab-M working group.

It is vendored so that `JsonSchemaDifferentialTest` runs offline and
deterministically (#292, differential check 5). Update it deliberately
when the specification's schema changes, together with the expected
findings of the test.

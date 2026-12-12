# Measured project metrics

These values were measured from the tracked source and the latest successful local test/coverage run before the login rate limiter change. They describe this repository state and are not estimates.

## Code, API, tests, and migrations

| Metric | Measured value |
| --- | ---: |
| Java production source | 2,630 lines |
| TypeScript/TSX production source | 2,755 lines |
| REST endpoint operations | 14 |
| Backend tests | 44 passed, 0 skipped |
| Frontend tests | 16 passed |
| Flyway migrations | 3 |

`cloc` was not installed. Source lines were counted from tracked Java and TypeScript files with `git ls-files` and `wc -l`; test directories/files, `node_modules`, and generated output were excluded:

```sh
git ls-files -z 'backend/**/*.java' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'

git ls-files -z 'frontend/**/*.ts' 'frontend/**/*.tsx' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*|*.test.ts|*.test.tsx|*.spec.ts|*.spec.tsx|*/node_modules/*|*/dist/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'
```

Endpoint operations are the method-level Spring MVC mappings in the controllers. Migrations are the versioned SQL files:

```sh
git grep -h -E '^[[:space:]]*@(Get|Post|Put|Delete|Patch)Mapping' -- backend/src/main/java/com/splitease | wc -l
git ls-files 'backend/src/main/resources/db/migration/V*.sql' | wc -l
```

Test counts come from `cd backend && DOCKER_HOST=unix:///var/run/docker.sock JWT_SECRET=01234567890123456789012345678901 DB_PASSWORD=test ./mvnw -B verify` and `cd frontend && npm test`.

## JaCoCo line coverage

The latest successful `./mvnw -B verify` generated `backend/target/site/jacoco/jacoco.xml`:

| Scope | Covered lines | Line coverage |
| --- | ---: | ---: |
| Overall | 581 / 725 | 80.1% |
| `com.splitease.expense` | 167 / 179 | 93.3% |
| `com.splitease.settlement` | 171 / 206 | 83.0% |
| `com.splitease.group` | 61 / 61 | 100.0% |

Reproduce the percentages from the generated XML:

```sh
python3 - <<'PY'
import xml.etree.ElementTree as ET

root = ET.parse("backend/target/site/jacoco/jacoco.xml").getroot()
for package in ("com/splitease/expense", "com/splitease/settlement", "com/splitease/group"):
    node = next(item for item in root.findall("package") if item.attrib["name"] == package)
    counter = next(item for item in node.findall("counter") if item.attrib["type"] == "LINE")
    covered, missed = int(counter.attrib["covered"]), int(counter.attrib["missed"])
    print(f"{package}: {covered}/{covered + missed} = {covered / (covered + missed):.1%}")

counter = next(item for item in root.findall("counter") if item.attrib["type"] == "LINE")
covered, missed = int(counter.attrib["covered"]), int(counter.attrib["missed"])
print(f"overall: {covered}/{covered + missed} = {covered / (covered + missed):.1%}")
PY
```

## Debt simplification benchmark

The JUnit benchmark uses seed `20261212` and generates 1,000 groups for each member count. Each group contains 5–20 random expenses, including at least one equal, one exact, and one percentage split, plus up to four valid settlements. Baseline is the number of distinct non-zero pairwise debts after netting; it is independently calculated and asserted equal to the service's `rawTransactionCount`. Each generated group's transfer set is asserted to settle every member balance exactly. Mean reduction is the arithmetic mean of per-group reductions; a zero baseline contributes 0%. Percentages are truncated down to two decimal places. The worst-case columns distinguish any increase from a case where simplification did not reduce the count.

Reproduce the table with:

```sh
cd backend
DOCKER_HOST=unix:///var/run/docker.sock \
JWT_SECRET=01234567890123456789012345678901 \
DB_PASSWORD=test \
./mvnw -B -Dtest=DebtSimplificationBenchmarkTest -Dsurefire.useFile=false test
```

| Members | Groups | Mean baseline | Mean simplified | Mean reduction | Worst simplified > baseline | Worst non-reduction (simplified >= baseline) |
| ---: | ---: | ---: | ---: | ---: | --- | --- |
| 4 | 1,000 | 5.837 | 2.998 | 48.23% | none | sample 227 (baseline 3, simplified 3) |
| 6 | 1,000 | 13.504 | 4.998 | 62.17% | none | none |
| 8 | 1,000 | 23.112 | 6.993 | 68.58% | none | none |
| 12 | 1,000 | 44.075 | 10.976 | 73.04% | none | none |

No sample in this run produced more simplified transfers than the pairwise baseline. One 4-member sample tied the baseline rather than reducing it; all 6-, 8-, and 12-member samples reduced it.

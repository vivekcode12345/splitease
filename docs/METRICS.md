# Measured project metrics

These values were measured from tracked source and the current clean test run;
they are not estimates. `cloc` was not installed, so source lines use `git
ls-files` and `wc -l`. Counts exclude tests and generated/dependency output.
The Java total includes the archived Core Java implementation, shown separately
from the active backend.

## Code, API, tests, and migrations

| Metric | Measured value |
| --- | ---: |
| Java production source, total | 5,981 lines |
| Active backend Java source | 4,931 lines |
| Archived legacy Java source | 1,050 lines |
| TypeScript/TSX production source | 3,821 lines |
| REST endpoint operations | 24 |
| Backend tests | 105 passed, 0 skipped |
| Frontend tests | 59 passed |
| Flyway migrations | 8 |
| SQL statements for one page of 20 expenses with 5 splits each | 5 (Hibernate Statistics; asserted ≤ 8) |

These are physical line counts from tracked files. The Java commands exclude
test, target, and generated paths. The TypeScript command excludes test files,
test directories, node_modules, dist, and generated paths:

```sh
git ls-files -z -- '*.java' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*|*/target/*|*/generated/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'

git ls-files -z -- 'backend/**/*.java' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*|*/target/*|*/generated/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'

git ls-files -z -- 'legacy/**/*.java' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*|*/target/*|*/generated/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'

git ls-files -z -- 'frontend/**/*.ts' 'frontend/**/*.tsx' |
  xargs -0 -n1 sh -c 'case "$1" in */src/test/*|*.test.ts|*.test.tsx|*.spec.ts|*.spec.tsx|*/node_modules/*|*/dist/*|*/generated/*) exit 0;; esac; wc -l < "$1"' sh |
  awk '{sum += $1} END {print sum+0}'
```

REST operations count method-level Spring MVC mappings in controllers; class
`@RequestMapping` declarations are not counted as operations. Migrations are
versioned Flyway SQL files:

```sh
git grep -h -E '^[[:space:]]*@(Get|Post|Put|Delete|Patch)Mapping' -- backend/src/main/java/com/splitease | wc -l
git ls-files 'backend/src/main/resources/db/migration/V*.sql' | wc -l
```

Test counts and coverage are from this clean backend run, plus the frontend
commands:

```sh
cd backend && DOCKER_HOST=unix:///var/run/docker.sock JWT_SECRET=01234567890123456789012345678901 DB_PASSWORD=test ./mvnw -B clean verify
cd frontend && npm test
cd frontend && npm run lint
cd frontend && npm run build
```

## JaCoCo line coverage

The clean verification generated `backend/target/site/jacoco/jacoco.xml`.
Percentages below are truncated to two decimal places; covered and total lines
are included so the values can be checked directly.

| Package | Covered / total lines | Line coverage |
| --- | ---: | ---: |
| `com.splitease` | 1 / 3 | 33.33% |
| `com.splitease.activity` | 39 / 39 | 100.00% |
| `com.splitease.auth` | 92 / 99 | 92.92% |
| `com.splitease.auth.dto` | 9 / 9 | 100.00% |
| `com.splitease.common.dto` | 25 / 33 | 75.75% |
| `com.splitease.common.exception` | 134 / 136 | 98.52% |
| `com.splitease.common.idempotency` | 63 / 80 | 78.75% |
| `com.splitease.config` | 11 / 11 | 100.00% |
| `com.splitease.expense` | 395 / 407 | 97.05% |
| `com.splitease.group` | 130 / 131 | 99.23% |
| `com.splitease.group.dto` | 37 / 37 | 100.00% |
| `com.splitease.security` | 264 / 295 | 89.49% |
| `com.splitease.settlement` | 195 / 223 | 87.44% |
| `com.splitease.user` | 7 / 7 | 100.00% |
| **Overall** | **1,402 / 1,510** | **92.84%** |

Reproduce the package and overall line percentages with:

```sh
python3 - <<'PY'
import xml.etree.ElementTree as ET

root = ET.parse("backend/target/site/jacoco/jacoco.xml").getroot()
for package in root.findall("package"):
    counter = next(item for item in package.findall("counter") if item.attrib["type"] == "LINE")
    covered, missed = int(counter.attrib["covered"]), int(counter.attrib["missed"])
    total = covered + missed
    print(f"{package.attrib['name']}: {covered}/{total} = {(covered * 10000) // total / 100:.2f}%")

counter = next(item for item in root.findall("counter") if item.attrib["type"] == "LINE")
covered, missed = int(counter.attrib["covered"]), int(counter.attrib["missed"])
total = covered + missed
print(f"overall: {covered}/{total} = {(covered * 10000) // total / 100:.2f}%")
PY
```

## Debt simplification benchmark

The JUnit benchmark uses seed `20261212` and generates 1,000 groups for each
member count. Every group has random equal, exact, and percentage expenses
plus up to four valid settlements. The baseline is the count of distinct
non-zero pairwise debts after netting and is asserted to match the service's
`rawTransactionCount`. Each generated group's transfer set is asserted to
conserve money and settle every member balance exactly. The worst-case columns
distinguish increases from ties. No increase occurred; one 4-member sample
tied the baseline.

Reproduce the table with:

```sh
cd backend && DOCKER_HOST=unix:///var/run/docker.sock JWT_SECRET=01234567890123456789012345678901 DB_PASSWORD=test ./mvnw -B -Dtest=DebtSimplificationBenchmarkTest -Dsurefire.useFile=false test
```

| Members | Groups | Mean baseline | Mean simplified | Mean reduction | Worst simplified > baseline | Worst non-reduction (simplified >= baseline) |
| ---: | ---: | ---: | ---: | ---: | --- | --- |
| 4 | 1,000 | 5.837 | 2.998 | 48.23% | none | sample 227 (baseline 3, simplified 3) |
| 6 | 1,000 | 13.504 | 4.998 | 62.17% | none | none |
| 8 | 1,000 | 23.112 | 6.993 | 68.58% | none | none |
| 12 | 1,000 | 44.075 | 10.976 | 73.04% | none | none |

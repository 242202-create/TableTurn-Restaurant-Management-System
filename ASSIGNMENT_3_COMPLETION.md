# Assignment 3 completion evidence

Snapshot: 2026-12-12. This status is based on the latest local verification and
does not claim GitHub publication or testing on a separate physical computer.

## Latest verified result

| Check | Result |
|---|---:|
| `mvn clean verify` | BUILD SUCCESS |
| JUnit | 71 tests, 0 failures, 0 errors |
| Whole-project line coverage | 71.83% (2,122 / 2,954 lines) |
| JaCoCo gate | 70% minimum passed |
| Checkstyle | 0 violations |
| PMD | 0 violations |
| CPD | 0 duplicate blocks |
| SpotBugs | 0 findings |
| Javadoc | Generated successfully |
| Executable JAR | `target/tableturn-1.0.0.jar`, Main-Class `tableturn.Main` |
| Packaged UI | 15 web files embedded in the JAR |
| Standalone JAR smoke test | Health, customer home and staff page returned HTTP 200 from a working directory outside the project |

PMD, CPD and SpotBugs were run with
`mvn pmd:pmd pmd:cpd spotbugs:spotbugs`. Current detailed reports are stored in
`quality-reports/after/`.

## Phase A - Implementation

The project includes Java packages and UML-mapped domain classes, Swing MVC,
Observer, Factory, Facade, Strategy and State patterns, preconditions/invariants,
custom exceptions, `java.util.logging`, collections/streams, JSON file persistence,
and synchronized background autosave. The submitted UML diagrams are present, but
their original approval cannot be verified without the approved originals or an
approval record.

On-demand Groq AI tools are available for:

- Staff > Feedback: summarize feedback.
- Admin > Menu: suggest a menu-item description.
- Admin/Manager > Reports: summarize aggregate report metrics.
- Staff > Customer chats: draft a reply for review; drafts are not sent automatically.

The Groq tests use a local mock server; no live provider call is claimed.

## Phase B - Testing

JUnit 4.13.2 and JaCoCo are configured. `mvn clean verify` currently passes all
71 tests and enforces the 70% whole-project line-coverage threshold. Test-first
evidence and representative boundary, invalid-input, API, payment, persistence,
and MVC tests are documented in the detailed evidence and Word report.

## Phase C - Refactoring and quality

Current Checkstyle, PMD, CPD and SpotBugs reports have no findings. The evidence
documents extracted services, before/after measurements, and remaining oversized
class responsibilities. Historical before metrics are retained as recorded
evidence; they were not rerun as part of this final verification.

## Phase D - CI and release

The build and tag-triggered release workflows, local `release/1.0.0` branch,
annotated `v1.0.0` tag, and executable JAR are present. The JAR now contains the
web UI and was smoke-tested from outside the project directory.

GitHub publication is not complete: no Git remote is configured, the local tag
does not point at current `HEAD`, and the worktree contains uncommitted changes.
The JAR has not been tested on a separate physical computer. These external
release steps are not represented as complete.

The detailed Word report is
`TableTurn_Assignment_3_Report_Ultimate_v2_FINAL.docx`. The original Word file
was open in Word, so this updated copy preserves the original and avoids an
overwrite conflict.

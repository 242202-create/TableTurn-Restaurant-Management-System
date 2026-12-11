# Assignment 3 completion evidence

## Verified local result

| Check | Result |
|---|---:|
| Maven build | BUILD SUCCESS |
| JUnit | 61 passed, 0 failures, 0 errors |
| Whole-project line coverage | 70.60% (1,700 / 2,408 lines) |
| JaCoCo quality gate | Passed at 70% |
| Checkstyle | 0 violations |
| PMD | 0 violations |
| CPD | 0 duplicate blocks |
| SpotBugs | 0 findings |
| Javadoc | Generated without warnings |
| Executable JAR | `target/tableturn-1.0.0.jar` |
| Main-Class | `tableturn.Main` |

## Implementation

- Added `OrderFactory` and `PaymentStrategyFactory` creational patterns.
- Extracted `OrderWorkflow` and `AccountSecurity` from `Store`.
- Added daemon background autosave with synchronized persistence and shutdown hook.
- Added named constants for Store limits and CashPaymentStrategy arithmetic.
- Added explicit preconditions, postconditions and order invariants.
- Added Strategy, State, Observer and Facade/MVC structure.
- Extracted duplicate Stripe request handling into a shared `send()` helper.
- Extracted Stripe checkout recovery helpers; `createStripeCheckout` is 62 lines, down from 130.
- Added synchronized state, observer and external-payment locking.
- Added JSON persistence, streams, collections, Swing events and logging.

## Testing evidence

- 61 JUnit tests cover domain, persistence, Store workflows, HTTP routes, Stripe verification,
  MVC controller behavior and boundary/error cases.
- `PublicApiDocumentationTest` audits all public method Javadocs.
- `SourceHygieneTest` rejects stdout logging and unfinished source markers.
- `UnusedCodeAuditTest` rejects private methods with no call or method-reference.
- Test-first evidence:
  - `54f0954` added a failing order-invariant test.
  - `f35b838` implemented the invariant and made the test pass.
- The whole-project JaCoCo gate is enforced in `pom.xml`.

## Quality evidence

| Metric | Before | After |
|---|---:|---:|
| Checkstyle | 2,190 | 0 |
| PMD | 9 | 0 |
| SpotBugs | 49 | 0 |
| CPD duplicate blocks | 1 | 0 |
| Longest Store method | 130 lines | 62 lines |
| Whole-project line coverage | 29.5% | 70.60% |
| Javadoc warnings | 66 | 0 |

Reports are stored under `quality-reports/after/`.

## Screenshots

The following evidence is stored under `assignment-evidence/screenshots/`:

- Customer home
- Staff login
- Staff dashboard
- Quality summary
- JaCoCo report
- Checkstyle report
- CPD report

The detailed report is
`TableTurn_Assignment_3_Report_Ultimate_v2.docx`.

## External items requiring user/system access

- No GitHub remote URL was provided, so push, remote tag publication and GitHub Release
  publication are not claimed complete.
- No second physical device was supplied, so the JAR was not claimed to be tested on a
  second device.
- Live Stripe and wallet tests require authorized production credentials and HTTPS.

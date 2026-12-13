# TableTurn Assignment 3 - Detailed Phase Evidence

## Phase A - Construction and Design Patterns

### UML implementation mapping

| UML element | Implementation | Evidence |
|---|---|---|
| Customer | `Customer` | account fields, public/private serialization |
| MenuItem | `MenuItem` | menu data and image metadata |
| Order | `Order` | status, payment, items, bill, invariants |
| OrderItem | `OrderItem` | line item snapshot and rounded total |
| Store | `Store` | application facade, shared model state and persistence; still a large class |
| PaymentStrategy | `PaymentStrategy` | strategy contract |
| CashPaymentStrategy | `CashPaymentStrategy` | cash settlement implementation |
| OrderState | `OrderState` | legal state transitions |
| StaffSwingController | `StaffSwingController` | MVC controller/facade |
| StaffSwingApp | `StaffSwingApp` | Swing view and event handling |
| Main | `Main` | HTTP server and REST API |

The six supplied class/use-case/sequence/state diagrams are included in
`assignment-evidence/uml/` and `assignment-evidence/diagrams.html`. Their presence
does not establish that these are the originally approved diagrams; approval proof
was not provided.

### Patterns that solve real problems

- **Factory:** `OrderFactory` prevents browser-supplied prices/totals from becoming
  authoritative and centralizes order construction.
- **Factory:** `PaymentStrategyFactory` centralizes strategy selection.
- **Facade:** `StaffSwingController` hides Store and persistence details from Swing.
- **Strategy:** `PaymentStrategy` separates payment settlement behavior.
- **State:** `OrderState` enforces valid workflow transitions.
- **Observer:** `ChangeObserver` lets Swing refresh after model changes.
- **MVC:** `Store`/domain = model, `StaffSwingController` = controller,
  `StaffSwingApp` = view.

### Formal contracts

| Method | Preconditions | Postconditions/invariants | Tests |
|---|---|---|---|
| `BillCalculator.calculate` | finite non-negative price; quantity 1-50 | finite rounded values; total >= subtotal | `BillCalculatorTest` |
| `CashPaymentStrategy.settle` | order exists; not cancelled/paid; cash method; valid amount | PAID; change and timestamps consistent | `CashPaymentStrategyTest` |
| `OrderFactory.create` | open restaurant; valid type/table/payment/items | server bill, unique id, valid order invariant | `StoreTest`, `StoreCoverageTest` |
| `Order.validateInvariants` | order supplied | positive id, item present, valid totals/status and time | `OrderInvariantTest` |
| `OrderWorkflow.apply` | order exists; known role/status | valid transition; status/timestamp updated | `OrderWorkflowTest` |
| `AccountSecurity.normalizePhone` | phone can normalize to Pakistani format | exact `03XXXXXXXXX` format | `AccountSecurityTest` |
| `AccountSecurity.validatePassword` | password supplied | 6-64 characters | `AccountSecurityTest` |
| `AutoSaveService.start` | service available | exactly one daemon scheduled worker | `AutoSaveServiceTest` |

### Concurrency

The application has:

- a cached HTTP thread pool;
- synchronized Store mutations;
- synchronized observer/session state;
- per-payment locks;
- a daemon background autosave scheduler.

Race conditions are avoided because all shared state mutation is serialized by
`synchronized` methods or a lock, and the autosave worker calls the same synchronized
save operation. The autosave worker is stopped by a JVM shutdown hook.

### Source hygiene

`SourceHygieneTest` fails if production Java contains `System.out.print`, `TODO`,
or `FIXME`. `PublicApiDocumentationTest` fails if a public method lacks Javadoc.
Current PMD, CPD and SpotBugs reports were generated separately with
`mvn pmd:pmd pmd:cpd spotbugs:spotbugs`.

### On-demand Groq AI tools

- Staff > Feedback: summarize up to 30 reviews, with review text bounded to 500
  characters; customer names and IDs are excluded.
- Admin > Menu: suggest an item description using its name and category.
- Admin/Manager > Reports: summarize aggregate sales/operations metrics only.
- Staff > Customer chats: draft a reply from recent messages, redacting detected
  email addresses and phone numbers. Staff must review and send it manually.

Each action requires staff confirmation. `GROQ_API_KEY` is read from the server
environment and `GROQ_MODEL` is optional. `GroqAiServiceTest` uses a local mock
HTTP server for the AI request/privacy/error cases; no live provider request was
made.

## Phase B - Testing and Coverage

### Test partition matrix

| Unit/feature | Valid partition | Invalid partition | Boundary values |
|---|---|---|---|
| Tax percentage | 0-100 finite | <0, >100, NaN, infinity | 0, 100 |
| Unit price | >=0 finite | negative, NaN, infinity | 0 |
| Quantity | integer 1-50 | 0, >50, non-integer | 1, 50 |
| Cash amount | >= bill total | below bill, non-finite, >10M | exact total |
| Order status | legal transition | unknown/illegal transition | PENDING, COMPLETED |
| Table | 1 to configured tables | 0, >tables, non-integer | 1, tables |
| Password | 6-64 characters | below 6, above 64 | 6, 64 |
| Phone | normalizable Pakistani number | malformed/empty | 10/12-digit forms |
| Stripe signature | valid HMAC within 300 seconds | missing/bad/expired | 300 seconds |
| Webhook payload | <=1 MB valid JSON | >1 MB/malformed | 1,000,000 bytes |
| ETA | 1-240 integer minutes | 0, >240, non-integer | 1, 240 |
| Tax setting | 0-30 | <0, >30 | 0, 30 |
| Tables setting | 1-100 integer | 0, >100, non-integer | 1, 100 |
| Refund amount | >0 and remaining balance | zero, negative, over remaining | exact remaining |
| Feedback rating | 1-5 integer | 0, 6, non-integer | 1, 5 |

### Test-first evidence

1. Commit `54f0954` added `OrderInvariantTest` and produced a failing Maven result.
2. Commit `f35b838` added the ready-time invariant and produced a passing result.
3. The test remains in the full suite and is rerun by `mvn clean verify`.

### Coverage

- 71 tests, 0 failures/errors (final `mvn clean verify`).
- Whole-project line coverage: 71.83% (2,122 / 2,954).
- JaCoCo minimum 70% is enforced by Maven.
- `assignment-evidence/public-api-test-audit.csv` is an earlier audit snapshot
  and was not regenerated in this final verification. JaCoCo suite execution does
  not prove a dedicated boundary test for every public method; the exhaustive
  method-by-method input-partition matrix remains incomplete.

## Phase C - Refactoring and Code Quality

### Refactoring commits

| Commit | Refactoring |
|---|---|
| `f46978e` | Extract order workflow rules |
| `3c4d3a5` | Extract account security rules |
| `129978b` | Add background autosave |
| `f6ee96c` | Add public API Javadoc audit |

### Before/after metrics

| Metric | Before | After |
|---|---:|---:|
| Checkstyle | 2,190 | 0 |
| PMD | 9 | 0 |
| SpotBugs | 49 | 0 |
| CPD duplicate blocks | 1 | 0 |
| Longest Store method | 130 | 62 |
| Whole-project coverage | 29.5% | 71.83% |
| Javadoc warnings | 66 | 0 |

The current reports were regenerated after the latest code changes. Store shrank
from 2,298 lines in the pre-extraction revision to 2,049 lines at this report
snapshot (249 fewer, about 10.8%). Customer, feedback/chat, reporting, menu and
payment-configuration workflows are extracted, but Store remains oversized; a
complete Store decomposition is not claimed. A final audit of every major class
and dedicated input-partition tests for every public method are also not complete.
`assignment-evidence/major-class-refactoring-audit.csv` records the measured
current state of all three production classes above 300 lines, including where a
valid before/after comparison is unavailable.

### Before/after snippets

#### 1. Order workflow

Before:

```java
if (next.equals("CANCELLED")) {
    if (!role.equals("ADMIN")) ...
} else {
    OrderState current = OrderState.from(o.status);
    ...
}
o.status = next;
```

After:

```java
OrderWorkflow.apply(o, next, role, System.currentTimeMillis());
save();
```

#### 2. Account security

Before:

```java
private static String pbkdf2(String pass, byte[] salt) {
    ...
}
private static void checkPassword(String p) { ... }
```

After:

```java
AccountSecurity.hashPassword(pass, salt);
AccountSecurity.validatePassword(pass);
AccountSecurity.normalizePhone(phone);
```

#### 3. Stripe duplication

Before:

```java
HttpRequest request = ...;
HttpResponse<String> response = CLIENT.send(...);
Map<String,Object> result = object(Json.parse(response.body()));
```

After:

```java
Map<String,Object> result = send(url, secretKey,
    idempotencyKey, fields, fallbackMessage);
```

#### 4. Stripe checkout method

Before: `createStripeCheckout` was 130 lines and mixed validation, provider-state
recovery and persistence.

After:

```java
CheckoutAttempt prepared =
    prepareCheckoutAttempt(id, previousSession, secret, attempt);
if (!prepared.url().isEmpty()) {
    return Map.of("url", prepared.url());
}
```

#### 5. Public API documentation

Before: 53 public Store methods had no Javadoc.

After:

```java
/**
 * Returns the active session for a token.
 *
 * @param token session token
 * @return session or null when expired/unknown
 */
public synchronized Session session(String token) { ... }
```

## Phase D - CI and Release

The local release configuration is present:

- build workflow runs on push and pull request;
- Maven verify is the quality gate;
- executable JAR has `tableturn.Main` in the manifest;
- semantic version is `1.0.0`;
- branch `release/1.0.0` exists;
- annotated tag `v1.0.0` exists;
- release workflow attaches the JAR;
- the JAR embeds all 15 web files;
- a smoke test from a working directory outside the project returned HTTP 200
  for `/api/health`, `/` and `/staff.html`.

External publication remains blocked because no GitHub repository URL/remote was
provided and no second physical device was supplied.

## Current verification and remaining evidence (2026-12-12)

- Final local build: `mvn clean verify` passed; 71 tests, zero failures/errors.
- Current measured JaCoCo: 71.83%, 2,122 / 2,954 lines; 70% gate passed.
- Current Checkstyle, PMD, CPD and SpotBugs reports: 0 findings/duplicates.
- `GroqAiServiceTest` verifies all four AI tools, data minimization, missing-key
  behavior, provider failures and malformed responses using localhost only.
- Current Store length is 2,049 lines. Its extracted service boundaries help, but
  order/payment, platform and persistence responsibilities remain in Store.
- The public-method CSV is an earlier JaCoCo inventory and was not regenerated for
  this final source snapshot. It is not proof of separate black-box tests for every
  public method.
- `assignment-evidence/major-class-refactoring-audit.csv` lists the three current
  classes above 300 lines and explicitly distinguishes measured history from
  classes that have no comparable pre-extraction snapshot.
- Supplied UML images are embedded, but their original approval status cannot be
  verified without the approved originals or approval record.
- Rotate the Groq credential that was pasted into chat. Configure the replacement
  only as the server's `GROQ_API_KEY` environment variable; do not commit it.

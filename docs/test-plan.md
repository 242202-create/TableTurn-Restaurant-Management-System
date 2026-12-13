# Test plan

## 4.1 Test suite

Tests use JUnit 4.13.2, mirror the package of the main code and are named method_condition_expectedResult. The 71 tests were run again on 13 December 2026 on the latest source and all passed.

| Test classes | Tests | What they check |
|---|---|---|
| BillCalculatorTest, CashPaymentStrategyTest | 8 | Tax, rounding, limits, change and invalid cash |
| OrderStateTest, OrderWorkflowTest, OrderInvariantTest | 8 | Legal and illegal status changes, role rules, ready time |
| AccountSecurityTest, StripeGatewayTest | 8 | Password and phone rules, webhook signatures |
| JsonTest, DomainSerializationTest, MenuItemTest | 10 | Parsing and saving and restoring objects |
| StoreTest, StoreCoverageTest, MainApiIntegrationTest | 23 | Order, menu, payment and HTTP flows |
| GroqAiServiceTest | 9 | AI tools against a local mock server |
| AutoSaveServiceTest, StaffSwingControllerTest | 2 | Background save and MVC updates |
| PublicApiDocumentationTest, SourceHygieneTest, UnusedCodeAuditTest | 3 | Javadoc and source rules |

## 4.2 Partitions and boundary values

| Input | Valid | Invalid | Boundaries |
|---|---|---|---|
| Quantity | 1 to 50 | 0, over 50, fraction | 1, 50 |
| Tax in bill | 0 to 100 | negative, over 100, NaN | 0, 100 |
| Tax setting | 0 to 30 | negative, over 30 | 0, 30 |
| Cash received | at least the total | below total, over 10 million | exact total |
| Table number | 1 to table count | 0, too large | 1, last table |
| Password length | 6 to 64 | under 6, over 64 | 6, 64 |
| Estimated minutes | 1 to 240 | 0, over 240 | 1, 240 |
| Feedback rating | 1 to 5 | 0, 6 | 1, 5 |

Black box tests check inputs and outputs taken from the requirements. White box tests follow the branches of status changes, payment checks and parsing.

## 4.3 Test first evidence

| Step | Commit | Result |
|---|---|---|
| Red: failing test added to OrderInvariantTest | 54f0954 | Build failed as expected |
| Green: ready time check added | f35b838 | Test passed |

Two complete cycles are listed; the second is at the end of this file. One more example is still needed.

## Test first example 2

| Step | Commit |
|---|---|
| Red: failing BillCalculatorTest contract added | a0d79ab |
| Green: BillCalculator implemented | 83edb0e |

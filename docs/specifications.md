# Specifications

## 3.2 Preconditions, postconditions and invariants

| Method | Precondition | Postcondition or invariant |
|---|---|---|
| BillCalculator.calculate | Price is finite and not negative; quantity 1 to 50 | Total is not less than subtotal |
| CashPaymentStrategy.settle | Unpaid, not cancelled cash order; enough cash | Status is Paid and change is recorded |
| OrderFactory.create | Restaurant open; valid type, table, payment and items | Unique order number and server calculated bill |
| Order.validateInvariants | Order supplied | Positive id, at least one item, ready time not before creation |
| OrderWorkflow.apply | Valid role and target status | Only legal status changes happen |

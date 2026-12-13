# TableTurn - Restaurant Website (Java)

[![TableTurn Java CI](../../actions/workflows/build.yml/badge.svg)](../../actions/workflows/build.yml)

Pure Java (JDK 17 or newer). No Maven, Spring, or database installation is required.
Data is automatically saved to `data/tableturn.json`.

## How to Run

1. Install JDK 17 or newer. Check it with `javac -version`.
2. On Windows, double-click `run.bat`. On Linux or macOS, run `./run.sh`.
3. Open the following addresses in a browser:
   - Customer: http://localhost:8080/
   - Staff (Admin/Kitchen): http://localhost:8080/staff.html
4. To test from a phone, connect the phone and PC to the same Wi-Fi network, then open the address
   `http://192.168.x.x:8080/` shown in the server window.

## Java Swing Staff Dashboard

- Build the executable JAR with `mvn clean verify`.
- The JAR includes the web UI and can be copied and run without the project's `web/` folder.
- Start the Swing staff application with `java -jar target/tableturn-1.0.0.jar --swing`.
- The default command `java -jar target/tableturn-1.0.0.jar` continues to start the web server.

## Logins and Accounts

**Customer:** A new customer creates an account while placing a cart order by selecting "New customer" and entering a name, mobile number, and password. Existing customers select "I have an account" and log in directly. Orders are available only after login. "My Orders" and password-change options are also available.
If a customer forgets a password, an administrator can reset it from Admin > Customers > Reset password.

**Staff:** Admin, Restaurant Owner, and Kitchen users log in through `staff.html`. When a new restaurant is created on the platform, the owner username and password create a Restaurant Owner login. From the Admin > **Staff** tab, administrators can create accounts for Owner, Admin, Kitchen, Manager, Cashier, Support, Restaurant Staff, Waiter, and Delivery roles and can set or delete passwords.

Local test accounts:
- `admin` / `admin123`
- `kitchen` / `kitchen123`

These passwords are not displayed on the website. For online hosting, default passwords are disabled, and `TT_ADMIN_PASS` and `TT_KITCHEN_PASS` must be set.

Manager staff can handle the kitchen, menu, QR codes, reports, billing, and refund requests. Cashier staff can view orders, record cash payments, and confirm verified wallet payments. Refund requests are approved and processed by an administrator from the Admin Payments tab.

## Six Features for the Three Roles

| # | Feature | Customer | Kitchen | Admin |
|---|---------|----------|---------|-------|
| 1 | QR-Based Menu | Scan a table QR code (camera or table code) or open the website link | Print QR codes from the QR Codes tab | Manage QR codes and reset keys |
| 2 | Online Food Ordering | Add items to the cart and place an order | Create new walk-in or phone orders | Create new orders |
| 3 | Dine-in and Parcel | Select Dine-in or Parcel on the home page | Select Dine-in or Parcel in New Order | Select Dine-in or Parcel |
| 4 | Order Tracking | Received > Preparing > Ready, My Orders | Update order status on the kitchen board | View the kitchen board and cancel orders |
| 5 | Menu Management | View the menu | Turn items sold-out on or off | Add, edit, and delete items; change prices and availability |
| 6 | Billing and Cash | View bills and paid status and print | Record cash payments | Record cash payments, view today's cash, and print |

Additional Admin features: Customers, Staff accounts, and Settings (name, tables, and tax).

When a customer has five open orders, a request to place another order is redirected to their **Open Orders** list. This list includes payment-pending orders, orders being processed at the restaurant, and completed but unpaid orders.

## Parcel and Dine-in

The customer page initially shows two options: **Parcel / Takeaway** (for collection from home or outside, with no table) and **Dine-in**.
When Dine-in is selected, the customer may use the **Scan table QR** camera scanner inside the page or enter the table number and the **Table code** printed below the QR code.

All table QR codes open the same restaurant menu, but each table has its own secret key. A customer cannot guess a table and use Dine-in from another location.
A normal phone camera app can also scan a table QR code and open the Dine-in menu directly.

The camera scanner requires HTTPS for in-page use. Local Wi-Fi HTTP may block camera access, so the table code can be used instead.
If a table QR code is leaked, go to Admin > QR Codes > **Reset table QR keys**.

## Menu QR (Parcel or Remote Ordering)

A **Restaurant Menu QR** is displayed on the customer start page. A printable poster is available at `menu-qr.html` and through Staff > QR Codes.
Scanning this QR code with a mobile camera opens the menu directly. The customer can then choose Dine-in or Parcel and place an order. The QR code always contains a link, and the phone camera may show a small "Open" banner. This banner cannot be removed, but the link text is no longer displayed on the poster or page.
The poster can be placed on the restaurant's website, Facebook or Instagram page, or entrance.

Every table has a separate Dine-in QR code. All QR codes open the same restaurant menu, but the selected table number is included.

## Menu Design (Flyer Style)

After scanning the QR code, customers see a menu-flyer-style page with a dark background, orange accents, separate category headings (for example, Main Dishes or Beverages), item names, prices, and short descriptions.
Customers use Add / + / - to build an order and then use the cart bar at the bottom to checkout. Categories, items, and prices can be changed from Staff > Menu using Add, Edit, or Delete. Updates automatically appear in the customer menu.
The top button can switch to the previous Classic view, whose styles are in `web/menu-theme.css`.

## Multiple Restaurants (Separate Menus, QR Codes, Staff, and Orders)

1. Open `http://localhost:8080/platform.html` and enter the `TT_PLATFORM_PASS` password. If it is not set, use the main administrator password.
2. Create a restaurant by entering its name, link name (for example, `lahori-dera`), and the owner's username and password. The new restaurant starts with an empty menu.
3. Restaurant links:
   - Customer: `http://SERVER/?r=lahori-dera&mode=parcel`
   - Staff: `http://SERVER/staff.html?r=lahori-dera`
   QR codes created under Staff > QR Codes belong to that restaurant.
4. One restaurant's menu and orders are never visible to another restaurant. Data is stored in `data/restaurants/<link-name>/tableturn.json`.
The first, or main, restaurant continues to use `http://SERVER/` without a `?r=` parameter.

## Restaurant Branding and Printed Menu

- Staff > Settings: set the name, tagline, phone number, address, website, currency ($, Rs, and others), and logo.
- Staff > Menu: add a food photo for each item. Photos are automatically resized.
- Staff > Menu > "Enter the whole printed menu quickly": paste lines in `Category | Name | Price | Description` format to import the complete menu in one step. Enter names, prices, and descriptions exactly as they appear on the printed menu. Use "Delete ALL items" to remove all demo items at once.
- Scanning the QR code opens the pamphlet with the logo, name, and menu. The customer then selects **Dine-in** or **Parcel**, chooses items and quantities, reviews the cart (item prices, quantity, and total), and places the order.

## Online Hosting

See `HOSTING.md`. On Windows, `run-public.bat` creates a temporary Cloudflare Tunnel for mobile data or other Wi-Fi networks. For stable, always-on access, deploy to Render, Railway, or a VPS.

## Payments: Stripe Cards and Easypaisa/JazzCash

- In Admin > **Payments**, set the restaurant's public HTTPS URL. For Stripe, set the secret key for a supported-country account, the webhook signing secret, and the three-letter currency code. The currency must match the units used for menu prices. The app does not perform currency conversion.
- In the Stripe Dashboard, create an endpoint using the webhook URL shown in the app. Subscribe to `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed`, and `refund.updated`. Leaving a secret-key field blank preserves the saved value. Enable card/debit methods only after configuration is complete.
- Customers are redirected to Stripe-hosted Checkout. The app does not receive or store card numbers or CVV values. An order is marked paid only after Stripe's signed webhook is received and the order amount and currency match. A customer can reopen a cancelled checkout from the order page.
- All payment options appear in Checkout, while methods not configured or enabled by the restaurant remain disabled. Both card and **Online** payment use Stripe Checkout.
- For Easypaisa/JazzCash, enter the account-holder name, wallet number, and instructions, then enable the method. The customer transfers the exact amount and submits a receipt reference. An Admin or Cashier verifies the reference in their wallet and selects **Confirm verified wallet payment**. A customer's reference alone is not proof of payment.
- For testing, use Stripe test keys and a test webhook endpoint. Confirm Stripe seller/account availability and supported currencies with the Stripe account. A PKR or other seller account is not guaranteed to be supported in every country. For production hosting, provide Stripe and wallet secrets through environment variables: `TT_STRIPE_SECRET_KEY`, `TT_STRIPE_WEBHOOK_SECRET`, `TT_STRIPE_PUBLIC_BASE_URL`, `TT_STRIPE_CURRENCY`, `TT_JAZZCASH_*`, and `TT_EASYPAISA_*`. Environment secrets are not saved in JSON. Never share credentials in GitHub or chat.

## Six Features and Where to Find Them

| # | Feature | Location |
|---|---------|----------|
| 1 | QR-Based Menu | Staff > QR Codes (unique QR for each table with printing) / `index.html` menu |
| 2 | Online Food Ordering | `index.html` cart and Place Order, `POST /api/orders` |
| 3 | Dine-in and Parcel | **Parcel:** open the website link from home (no table). **Dine-in:** scan the QR at the table (`?table=5&k=...`); each table has a secret key |
| 4 | Order Tracking | Customer page: Received > Preparing > Ready (updates every 4 seconds) |
| 5 | Admin Menu Management | Staff > Menu: Add / Edit / Delete / price / sold-out toggle |
| 6 | Digital Billing and Cash | Staff > Billing: bill and tax, cash received, change, and print |

## How Parcel and Dine-in Work

- **Parcel (from home or outside):** Open the normal website link (WhatsApp, Facebook, poster, or Parcel QR) > menu > login > place order. Collect the order from the restaurant.
- **Dine-in (inside the restaurant):** Each table has a separate QR code. All QR codes open the same restaurant menu, but the table number and secret key are included in the QR code.
  Dine-in orders can be placed only from the real table QR code. Guessing a table number or link from another location does not work because the server verifies the key.
- If a table QR link is leaked, go to Admin > QR Codes > **Reset table QR keys**, then print the new QR codes. The old codes become invalid.

## Workflow

Scan QR > Menu > Place Order > Kitchen: "Start preparing" > "Mark ready" > Customer tracks the order >
Admin records the cash payment in Billing > Kitchen marks "Served / Picked up".

## Automated Verification

- Run local API and end-to-end smoke tests:
  - `powershell -ExecutionPolicy Bypass -File test-improvements.ps1`
- Run browser Parcel/Dine-in and checkout tests:
  - Start the app on port `8098`
  - `cd tests`
  - `npm install`
  - `npx playwright install chromium`
  - `npm run test:browser`
- Stripe and public-HTTPS live tests require real credentials from an authorized restaurant administrator:
  - Set `TT_TEST_BASE_URL`, `TT_TEST_PHONE`, and `TT_TEST_PASSWORD`
  - Run `powershell -ExecutionPolicy Bypass -File test-production-payments.ps1`
- Real wallet receipt verification and physical phone-camera tests must be performed with the restaurant's actual JazzCash/Easypaisa account and a phone/browser using HTTPS.

## Refund Approval, Feedback, Contacts, and Chat

- A signed-in customer can request a full or partial refund from the order-tracking page. Admin > Payments displays refund requests. An administrator approves or rejects them with a recorded reason, username, and timestamp. Rejection requires a reason. Customers can see the current refund status and in-app notifications.
- Stripe refunds are submitted to Stripe when an administrator processes an approved request. For cash and wallet payments, staff must send the money outside the app first, then select **Process refund** to record it as refunded. The app does not claim that a manual transfer was sent automatically.
- After an order is ready, the customer who placed it can rate each ordered menu item separately for quality, taste, quantity, presentation, and price, and submit restaurant-service or department/staff feedback. Feedback is verified against the customer's own order and item. Administrators and managers can review all restaurant feedback. Department staff can see matching feedback and reply.
- Admin > Settings stores restaurant, owner, support, kitchen, and service phone numbers. Customer menu pages display available contacts as tap-to-call links. The customer Contact button opens a restaurant-scoped conversation. Authenticated browser sessions use server-signalled long-poll events so saved messages, feedback, and refund decisions refresh promptly without repeatedly polling on a fixed timer.
- Restaurant Owner has a dedicated `staff.html` dashboard for that restaurant's feedback, rating summary, contact details, and customer conversations. Staff > Feedback and Staff > Customer Chats provide role-filtered complaint, feedback, and reply tools. Kitchen users are limited to food/kitchen feedback and conversations. Support and service roles have their designated dashboard access. Data is persisted in that restaurant's `tableturn.json` store.
- Optional Groq AI tools are available on demand. Staff > Feedback summarizes reviews; Admin > Menu suggests item descriptions; Admin/Manager > Reports summarizes aggregate sales metrics; and staff chat can draft a reply for staff review. Replies are never sent automatically.

For local Windows use, start with `run-groq.bat` and enter an API key created in the Groq Console when prompted. Input is hidden, and the key is not saved to a file. Do not paste the key into chat, source code, or the browser. The launcher compiles and starts the server with `GROQ_API_KEY` set only for that server process.

For hosted deployments, configure `GROQ_API_KEY` in the hosting provider's environment or secrets settings, then restart the service. You may optionally set `GROQ_MODEL`; the default is `openai/gpt-oss-120b`. Requests run only after a staff member selects an AI action and confirms.

Feedback requests send only review text, type, and rating (up to 30 reviews with 500 characters each). Menu suggestions send the item name and category. Report summaries send aggregate metrics only. Chat drafts send up to eight recent messages with email addresses and phone numbers redacted. Stored customer names, IDs, and order IDs are excluded, but message text itself may contain personal details.

Without a configured key, the endpoint explains how to configure it, while the rest of the application continues to work.

## Folder Structure

```
src/main/java/tableturn/Main.java       web server + REST API
src/main/java/tableturn/Store.java      application facade, shared model state and persistence
src/main/java/tableturn/*Service.java   extracted customer, feedback, menu, reporting and payment workflows
src/main/java/tableturn/Customer.java   customer account (hashed password)
src/main/java/tableturn/Json.java       small JSON parser/writer
web/jsqr.js                             QR scanner library (jsQR, Apache-2.0, license: web/jsqr-LICENSE.txt)
src/main/java/tableturn/MenuItem.java, Order.java, OrderItem.java, ApiException.java
web/index.html                          customer website
web/staff.html                          kitchen and admin website
web/style.css, web/qrcode.js            design and offline QR library
data/tableturn.json                     automatically created database file (hosting uses /data)
Dockerfile, render.yaml, HOSTING.md     online hosting
```

## Notes (For Presentation or Viva)

- Prices and bills are calculated on the server; the browser is not trusted.
- Item names and prices are copied into each order, so changing the menu does not change older bills.
- Tax percentage can be changed in Staff > Settings and applies only to new orders.
- Passwords are hashed with PBKDF2. After too many incorrect passwords, login is temporarily blocked. Customers can view only their own orders.
- HTTPS is provided by hosting services such as Render and Railway. On a private VPS, use Caddy or Nginx.

## Menu Pamphlet Photo, Item List, and Estimated Time (NEW)

1. **Staff > Settings > Menu pamphlet picture:** Upload an image of the printed menu/pamphlet. The image is automatically resized. Set the **Normal preparation time** in minutes on the same page.
2. **Staff > Menu > "Enter the whole printed menu quickly":** Paste the same items from the pamphlet in `Category | Name | Price | Description` format and import them. Keep names, prices, and descriptions exactly as printed.
3. After a customer scans the QR code, the **pamphlet image appears at the top** and can be tapped to zoom. The matching item list appears below with Add / + / - / quantity / total controls. The customer selects Dine-in or Parcel first.
4. **Estimated time:** Before placing an order, the page shows "about N minutes." After ordering, the tracking page shows "Ready in about N min" and the estimated ready time. The estimate is the normal preparation time plus 2 minutes for each waiting or cooking order, capped at an additional 40 minutes.
5. **Kitchen board:** Each order shows a ready-time countdown and an "Overdue" warning, plus a **+5 min** button that immediately updates the customer's new estimate.

## Chaudhary Pizza Pamphlet Demo

- For new, empty local installations, the Chaudhary Sweets & Bakers pizza pamphlet and its 57 size/price variants are automatically seeded. The QR poster in `menu-qr.html` opens `/` in Parcel mode, while customers can also select Dine-in from this menu.
- Each pizza size is a separate orderable item (for example, `Malai Boti (Medium)`). Add, quantity, and cart calculations use that size's price. Special, Square Special, and Traditional Pizza prices follow the pamphlet. Bihari Kabab square-size rates include the extra charges shown in the pamphlet.
- The default image is seeded from `web/chaudhary-pizza-menu.png`. Existing restaurant data is not overwritten. To replace it, update the menu and settings under Admin > Menu and Settings.

## Team members
- Aryan Ahmed (242239)
- Muhammad Usman (242202)
- Muhammad Daim Rasheed (242197)
- Muhammad Hamad Rafique (242227)

Documents are in `docs/`.

## Data file format
Data is saved as one JSON object in `data/tableturn.json` (other restaurants: `data/restaurants/<name>/tableturn.json`). It is written to a temporary file first and then moved over the old file.

| Key | Content |
|---|---|
| restaurantName, tables, taxPercent, currency, prepMinutes | Restaurant settings |
| menu | Items: id, name, price, category, availability |
| orders | Items, type, table, status, payment status and totals |
| customers, staff | Accounts with hashed passwords |
| refunds, feedback, conversations, auditLogs | Records of each feature |
| nextMenuId, nextOrderId, nextCustomerId | Next numbers to assign |

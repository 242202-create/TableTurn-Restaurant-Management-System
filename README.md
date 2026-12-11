<<<<<<< HEAD
# TableTurn - Restaurant Website (Java)

[![TableTurn Java CI](../../actions/workflows/build.yml/badge.svg)](../../actions/workflows/build.yml)

Pure Java (JDK 17 or newer). Koi Maven / Spring / database install nahi karni.
Data automatically `data/tableturn.json` mein save hota hai.

## Run kaise karein
1. JDK 17+ install karein (check: `javac -version`).
2. **Windows:** `run.bat` par double-click.  **Linux/Mac:** `./run.sh`
3. Browser kholein:
   - Customer: http://localhost:8080/
   - Staff (Admin/Kitchen): http://localhost:8080/staff.html
4. Phone se test: phone aur PC same WiFi par hon, server window mein dikhaya gaya
   `http://192.168.x.x:8080/` kholein.

## Java Swing staff dashboard
- Build the executable JAR with `mvn clean verify`.
- The JAR includes the web UI; it can be copied and run without the project's `web/` folder.
- Start the Swing staff application with `java -jar target/tableturn-1.0.0.jar --swing`.
- The default command `java -jar target/tableturn-1.0.0.jar` continues to start the web server.

## Logins aur accounts
**Customer:** naya customer cart ke waqt "New customer" se account banata hai (naam + mobile + password); purana customer
"I have an account" se seedha login karta hai. Order sirf login ke baad hota hai. "My Orders", password change.
Password bhool jaye to Admin > Customers > Reset password.

**Staff:** Admin, Restaurant Owner aur Kitchen `staff.html` se login karte hain. Platform par naya restaurant banate waqt owner username/password se Restaurant Owner login banta hai. Admin > **Staff** tab se naye staff accounts (Owner/Admin/Kitchen/Manager/Cashier/Support/Restaurant Staff/Waiter/Delivery) ban sakte hain,
password set/delete ho sakta hai. Local test ke built-in logins: `admin` / `admin123`, `kitchen` / `kitchen123`.
Website par ye passwords nahi dikhte. Online hosting par default password band hai: `TT_ADMIN_PASS` aur `TT_KITCHEN_PASS` zaroori hain.
Staff roles mein Manager kitchen, menu, QR, reports, billing aur refund request sambhal sakta hai; Cashier orders dekh kar cash record aur verified wallet payments confirm kar sakta hai. Refund request ko Admin Payments tab se approve aur process karta hai.

## Teeno roles ke paas 6 features
| # | Feature | Customer | Kitchen | Admin |
|---|---------|----------|---------|-------|
| 1 | QR-Based Menu | Table QR scan (camera ya table code) / website link | QR Codes tab (print) | QR Codes tab + keys reset |
| 2 | Online Food Ordering | Cart aur Place Order | New Order tab (walk-in/phone order) | New Order tab |
| 3 | Dine-in & Parcel | Home page par dono option | New Order mein Dine-in/Parcel | Same |
| 4 | Order Tracking | Received > Preparing > Ready, My Orders | Kitchen board (status badlo) | Kitchen board + Cancel |
| 5 | Menu Management | Menu dekhna | Sold-out on/off | Add, Edit, Delete, price, Sold-out |
| 6 | Billing & Cash | Apna bill, paid status, print | Cash payment record | Cash payment, aaj ka cash, print |
Admin ke extra: Customers, Staff accounts, Settings (naam, tables, tax).
Ek customer ke 5 open orders hone par naya order place karne ki koshish unke **Open Orders** par le jati hai. Is list mein payment pending, restaurant mein process ho rahe, aur completed-but-unpaid orders shamil hote hain.

## Parcel aur Dine-in
Customer page khulte hi do option dikhte hain: **Parcel / Takeaway** (ghar se, koi table nahi) aur **Dine-in**.
Dine-in dabane par **Scan table QR** (page ke andar camera scanner) ya table number + QR ke neeche likha **Table code** type karna hota hai.
Sab table QR ek hi restaurant ke menu par khulte hain; har table ki apni secret key hoti hai, isliye ghar se table guess karke dine-in nahi ho sakta.
Phone ka normal camera app se table QR scan karne par bhi seedha dine-in menu khulta hai.
Page ke andar camera scanner ke liye https chahiye (hosting par hota hai; local WiFi http par camera block ho sakta hai, tab table code use karein).
Agar table QR leak ho jaye: Admin > QR Codes > **Reset table QR keys**.

## Menu QR (parcel / ghar se)
Customer website ke start page par **Restaurant Menu QR** dikhta hai, aur `menu-qr.html` mein print karne wala poster hai (Staff > QR Codes mein link bhi hai).
Ye QR mobile camera se scan karne par seedha menu pamphlet kholta hai, wahan customer Dine-In ya Parcel chun kar order karta hai. (QR mein hamesha ek link hota hai - phone camera uska chhota "Open" banner dikhata hai, wo hata nahi sakte; lekin poster/page par link ka text ab nahi dikhta.) Is poster ko website, Facebook/Instagram ya restaurant ke darwaze par laga sakte hain.
Dine-in mein har table par apna QR hota hai; sab QR ek hi restaurant menu kholte hain, bas table number saath hota hai.

## Menu ka design (flyer style)
QR scan ke baad customer ko menu flyer jaisa dikhta hai: dark background, orange rang, har category ka alag heading (jaise Main Dishes / Beverages), item ka naam ---- price aur neeche chhoti description.
Har item par Add / + / − se order banta hai, neeche cart bar se checkout hota hai. Menu ki categories, items aur prices Staff > Menu se badalte hain (Add/Edit/Delete) aur customer menu mein khud update ho jate hain.
Upar ke button se purana Classic view bhi chun sakte hain (`web/menu-theme.css` mein design hai).

## Bohat se restaurants (har restaurant ka apna menu, QR, staff aur orders)
1. `http://localhost:8080/platform.html` kholein, password = `TT_PLATFORM_PASS` (agar set nahi to main admin ka password).
2. Naya restaurant banayein: naam, link name (jaise `lahori-dera`), owner ka username aur password. Naye restaurant ka menu khali hota hai.
3. Us restaurant ke links: customer `http://SERVER/?r=lahori-dera&mode=parcel`, staff `http://SERVER/staff.html?r=lahori-dera`. Un ke QR Staff > QR Codes mein khud us restaurant ke liye banate hain.
4. Ek restaurant ka menu aur orders doosre ko kabhi nazar nahi aate. Data `data/restaurants/<link-name>/tableturn.json` mein hota hai.
Pehla (main) restaurant pehle ki tarah `http://SERVER/` par chalta hai, usmein `?r=` nahi lagta.

## Restaurant ki branding aur menu (printed pamphlet jaisa)
- Staff > Settings: naam, tagline, phone, address, website, currency ($, Rs ...) aur **logo**.
- Staff > Menu: har item ke saath **khane ki photo** laga sakte hain. Photo khud chhoti ho jati hai.
- Staff > Menu > "Enter the whole printed menu quickly": printed menu ki lines `Category | Naam | Price | Description` paste karke ek click mein poora menu import hota hai. Naam, price aur description wahi likhein jo printed menu mein hain. "Delete ALL items" se demo items ek saath hat jate hain.
- QR scan par pamphlet (logo, naam, menu) khulta hai, phir customer **Dine-In** ya **Parcel** chunta hai, items aur quantity chunta hai, cart mein dekhta hai (har item ka price, total quantity, total bill) aur order karta hai.

## Online hosting
Dekhein `HOSTING.md` (Windows par `run-public.bat` se mobile data / doosre Wi-Fi ke liye temporary Cloudflare Tunnel, ya stable 24/7 access ke liye Render/Railway/VPS deployment).

## Payments: Stripe cards + Easypaisa/JazzCash
- Admin > **Payments** mein restaurant ka public HTTPS URL set karein. Stripe ke liye apni supported-country account ki secret key, webhook signing secret, aur 3-letter currency code set karein. Currency menu prices ki units se match honi chahiye; app currency conversion nahi karti.
- Stripe Dashboard mein app ke dikhaye webhook URL ko endpoint banayein. `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed`, aur `refund.updated` events subscribe karein. Secret keys blank chhorne par saved value rahegi. Card/debit methods configuration complete hone ke baad enable karein.
- Customer ko Stripe-hosted Checkout par redirect kiya jata hai; app card number/CVV receive ya store nahi karti. Order sirf Stripe ke signed webhook aur matching order amount/currency verify hone ke baad paid hota hai. Cancelled checkout ko customer order page se dobara khol sakta hai.
- Checkout mein tamam payment options dikhte hain; jo restaurant ne configure aur enable nahi kiye woh disabled rehte hain. Card aur **Online** dono Stripe Checkout use karte hain.
- Easypaisa/JazzCash ke liye apna account-holder name, wallet number aur instructions enter karein, phir method enable karein. Customer exact amount transfer karke receipt reference deta hai. Admin/Cashier reference ko apne wallet mein verify karke **Confirm verified wallet payment** kare; customer ka reference dena akela payment proof nahi hai.
- Test mode mein Stripe test keys aur test webhook endpoint use karein. Stripe seller/account availability aur supported currency apne Stripe account se confirm karein (PKR ya har mulk ka seller account supported hona guaranteed nahi). Production hosting par Stripe aur wallet secrets environment variables se dein: `TT_STRIPE_SECRET_KEY`, `TT_STRIPE_WEBHOOK_SECRET`, `TT_STRIPE_PUBLIC_BASE_URL`, `TT_STRIPE_CURRENCY`, `TT_JAZZCASH_*` aur `TT_EASYPAISA_*`. Environment secrets JSON mein save nahi hotay. Credentials GitHub ya chat mein share na karein.

## 6 Features aur unki jagah
| # | Feature | Kahan |
|---|---------|-------|
| 1 | QR-Based Menu | Staff > QR Codes (har table ka alag QR, print bhi) / `index.html` menu |
| 2 | Online Food Ordering | `index.html` cart + Place Order, `POST /api/orders` |
| 3 | Dine-in & Parcel | **Parcel:** customer ghar se website link kholta hai (koi table nahi). **Dine-in:** sirf table par laga QR scan karke (`?table=5&k=...`), har table ki apni secret key hoti hai |
| 4 | Order Tracking | Customer page: Received > Preparing > Ready (har 4 sec auto-update) |
| 5 | Admin Menu Management | Staff > Menu: Add / Edit / Delete / price / Sold-out toggle |
| 6 | Digital Billing & Cash | Staff > Billing: bill + tax, cash received, change, print |

## Parcel aur Dine-in kaise kaam karte hain
- **Parcel (ghar se):** customer website ka normal link kholta hai (WhatsApp/Facebook/poster/parcel QR se) > menu > login > order. Restaurant se aakar collect karta hai.
- **Dine-in (restaurant mein):** har table par us table ka apna QR hota hai. Sab QR ek hi restaurant ke menu par khulte hain, magar table number aur secret key QR mein hoti hai.
  Dine-in order sirf asli table QR se ho sakta hai; ghar se table number ya link guess karke dine-in order nahi ho sakta (server key check karta hai).
- Agar kisi table QR ka link leak ho jaye: Admin > QR Codes > **Reset table QR keys**, phir naye QR print karein (purane band ho jate hain).

## Workflow
QR scan > Menu > Order > Kitchen "Start preparing" > "Mark ready" > Customer track kare >
Admin Billing mein "Record cash payment" > Kitchen "Served / Picked up".

## Automated verification

- Run local API and end-to-end smoke tests:
  - `powershell -ExecutionPolicy Bypass -File test-improvements.ps1`
- Run browser Parcel/Dine-In and checkout tests:
  - Start the app on port `8098`
  - `cd tests`
  - `npm install`
  - `npx playwright install chromium`
  - `npm run test:browser`
- Stripe and public-HTTPS live tests require real credentials from an authorized restaurant admin:
  - Set `TT_TEST_BASE_URL`, `TT_TEST_PHONE`, and `TT_TEST_PASSWORD`
  - Run `powershell -ExecutionPolicy Bypass -File test-production-payments.ps1`
- Real wallet receipt verification and physical phone camera tests must be performed with the restaurant's actual JazzCash/Easypaisa account and a phone/browser using HTTPS.

## Refund approval, feedback, contacts and chat
- A signed-in customer can request a full or partial refund from the order tracking page. Admin > Payments lists refund requests; an Admin approves or rejects with a recorded decision reason, username and timestamp. Rejection requires a reason. Customers see the current refund status and in-app notifications.
- Stripe refunds are sent to Stripe when Admin processes an approved request. For cash and wallet payments, staff must send the money outside the app first, then confirm **Process refund** to record it as refunded. The app does not claim that a manual transfer was sent automatically.
- After an order is ready, the ordering customer can rate each ordered menu item separately for quality, taste, quantity, presentation and price, and submit restaurant-service or department/staff feedback. Feedback is verified against the customer's own order and item. Admin and managers can review all restaurant feedback; department staff see matching feedback and can reply.
- Admin > Settings stores restaurant, owner, support, kitchen and service phone numbers. Customer menu pages show available contacts as tap-to-call links. The customer Contact button opens a saved, restaurant-scoped conversation. Authenticated browser sessions use server-signalled long-poll events so saved messages, feedback and refund decisions refresh promptly without repeatedly polling on a fixed timer.
- Restaurant Owner has a dedicated `staff.html` dashboard with that restaurant's feedback, rating summary, contact details and customer conversations. Staff > Feedback and Staff > Customer chats provide role-filtered complaint, feedback and reply tools. Kitchen is limited to food/kitchen feedback and conversations; support and service roles have their designated dashboard access. Data is persisted in that restaurant's `tableturn.json` store.
- Optional Groq AI tools are available on demand: Staff > Feedback summarizes reviews; Admin > Menu suggests an item description; Admin/Manager > Reports summarizes aggregate sales metrics; and staff chat can draft a reply for staff review (it is never auto-sent). For local Windows use, start with `run-groq.bat` and enter an API key created in the Groq Console when prompted; input is hidden and the key is not saved to a file. Do not paste the key into chat, source code, or the browser. The launcher compiles and starts the server with `GROQ_API_KEY` set only for that server process. On hosted deployments, configure `GROQ_API_KEY` in the hosting provider's environment/secrets settings, then restart the service. Optionally set `GROQ_MODEL` there; the default is `openai/gpt-oss-120b`. Requests run only after a staff member clicks an AI action and confirms. Feedback sends only review text/type/rating (up to 30 reviews, 500 characters each); menu suggestions send item name/category; report summaries send aggregate metrics only; chat drafts send up to eight recent messages with email addresses and phone numbers redacted. Stored customer names, IDs, and order IDs are excluded, but message text may itself contain personal details. Without a configured key, the endpoint reports how to configure it; other app features continue to work.

## Folder structure
```
src/main/java/tableturn/Main.java       web server + REST API
src/main/java/tableturn/Store.java      application facade, shared model state and persistence
src/main/java/tableturn/*Service.java   extracted customer, feedback, menu, reporting and payment workflows
src/main/java/tableturn/Customer.java   customer account (hashed password)
src/main/java/tableturn/Json.java       chhota JSON parser/writer
web/jsqr.js                   QR scanner library (jsQR, Apache-2.0, license: web/jsqr-LICENSE.txt)
src/main/java/tableturn/MenuItem.java, Order.java, OrderItem.java, ApiException.java
web/index.html                customer website
web/staff.html                kitchen + admin website
web/style.css, web/qrcode.js  design + offline QR library
data/tableturn.json           auto-created database file (hosting par /data)
Dockerfile, render.yaml, HOSTING.md   online hosting
```

## Note (viva ke liye)
- Prices aur bill server par calculate hote hain (browser par bharosa nahi kiya jata).
- Order mein item ka naam/price copy hota hai, isliye menu badalne se purane bills nahi badalte.
- Tax % Staff > Settings se badal sakte hain (sirf naye orders par lagta hai).
- Passwords PBKDF2 se hash hote hain; galat password par lock lagta hai; customer sirf apna order dekh sakta hai.
- HTTPS hosting service deti hai (Render/Railway). Apne VPS par Caddy/Nginx lagayein.


## Menu pamphlet ki tasveer + items ki list + Estimated time (NEW)
1. **Staff > Settings > Menu pamphlet picture**: printed menu/pamphlet ki image upload karein (khud chhoti ho jati hai). Isi page par **Normal preparation time** (minutes) bhi set karein.
2. **Staff > Menu > "Enter the whole printed menu quickly"**: pamphlet ke wahi items (Category | Naam | Price | Description) paste karke import karein. Naam, price, description bilkul wahi.
3. Customer QR scan kare to **upar pamphlet ki image** (tap karke zoom), **neeche wahi items ki list** (Add / + / - / quantity / total) khulti hai. Pehle Dine-In ya Parcel chunta hai.
4. **Estimated time**: order dene se pehle "about N minutes" dikhta hai; order ke baad tracking page par "Ready in about N min" aur ready hone ka waqt. Time = normal prep time + har waiting/cooking order ke liye 2 min (max +40).
5. **Kitchen board**: har order par ready hone ka countdown, "Overdue" warning, aur **+5 min** button (customer ko naya time foran dikhta hai).

## Chaudhary Pizza pamphlet demo
- Naye, khaali local installs par uploaded Chaudhary Sweets & Bakers pizza pamphlet aur uski 57 size/price variants automatically seed hoti hain. QR poster (`menu-qr.html`) ka QR `/` menu ko Parcel mode mein kholta hai; customer isi menu se Dine-In tab bhi chun sakta hai.
- Har pizza size alag orderable item hai (misal: `Malai Boti (Medium)`); Add/quantity/cart bill usi size ki price use karta hai. Special, Square Special aur Traditional Pizza ke prices pamphlet ke mutabiq rakhe gaye hain; Bihari Kabab ke square-size rates mein pamphlet ke extra charges shamil hain.
- Tasveer `web/chaudhary-pizza-menu.png` se default seed hoti hai. Existing restaurant data ka menu overwrite nahi hota: usay replace karne ke liye Admin > Menu aur Settings mein update karein.
=======
# TableTurn-Restaurant-Management-System
>>>>>>> 685af24ee7f3d1acb52162a155761110ef48b8de

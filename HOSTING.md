# TableTurn - Online Hosting (Method B)

The server runs on the internet 24/7, so a PC does not need to stay on. QR codes use a fixed HTTPS link.

## Required Settings (The Same for Every Hosting Provider)

| Setting | Value |
|---------|-------|
| Build | `Dockerfile` in the project folder |
| Port | The hosting provider supplies `PORT`; the app uses it automatically |
| `TT_ADMIN_PASS` | Administrator password (minimum 8 characters) - **required** |
| `TT_KITCHEN_PASS` | Kitchen password - **required** |
| `TT_STRIPE_SECRET_KEY` | Stripe secret key (optional; production secret) |
| `TT_STRIPE_WEBHOOK_SECRET` | Stripe webhook signing secret (optional) |
| `TT_STRIPE_PUBLIC_BASE_URL` | Public HTTPS site origin (optional) |
| `TT_STRIPE_CURRENCY` | Three-letter Stripe currency code (optional) |
| `TT_JAZZCASH_ACCOUNT_NAME/NUMBER/INSTRUCTIONS` | JazzCash merchant details (optional) |
| `TT_EASYPAISA_ACCOUNT_NAME/NUMBER/INSTRUCTIONS` | Easypaisa merchant details (optional) |
| Persistent disk or volume | Mount path: `/data`, where `tableturn.json` is stored |
| Health-check path | `/api/health` |

If `TT_ADMIN_PASS` or `TT_KITCHEN_PASS` is not set, the server creates a random temporary password on every start and shows it only in the hosting **Logs**. The default `admin123` password is never used in hosted deployments.

> Without disk storage, data is lost whenever the container restarts or is redeployed. This includes menus, orders, and customer accounts. It may be sufficient for a viva demo, but persistent disk storage is essential for a real restaurant. Disk storage is often available only on paid plans. Check the hosting provider's current plan and price.

## Temporary Access from Mobile Data or Another Wi-Fi Network (Windows)

To open the website outside the same Wi-Fi network, the server needs a public internet address. For testing or demonstrations, Cloudflare Tunnel can be used without router port forwarding.

1. Install [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/) on the PC.
2. In the project folder, double-click `run-public.bat` and enter two different, strong passwords (at least 12 characters).
3. Open the complete `https://....trycloudflare.com` address shown in the command window on a phone using mobile data or another Wi-Fi network. Add `/staff.html` to the same address for the staff page. QR codes generated there use the public address.

The Quick Tunnel address is temporary. The PC running the tunnel and server must remain on and connected to the internet. The link is publicly accessible, so use strong passwords. Do not use it for a production or live restaurant. Remote access ends when the tunnel is stopped. Data remains in `data/tableturn.json` on this PC. Use the deployment options below for 24/7 access and a stable address.

## Render (Docker)

1. Push the project to GitHub. `out/` and `data/tableturn.json` should be ignored.
2. In Render, select New > Web Service, choose the repository, and set Runtime to **Docker**.
3. Add `TT_ADMIN_PASS` and `TT_KITCHEN_PASS` to the environment variables.
4. On a paid plan, open Disks > Add Disk and set Mount Path to `/data`.
5. Set Health Check Path to `/api/health`, then deploy.
6. Open `/staff.html` on the assigned link (for example, `https://xxxx.onrender.com`) and log in as administrator. Open **QR Codes** > Generate > Print.
   The QR address will match the address used to open the staff page, so always open the staff page from the public link.

An optional `render.yaml` Blueprint is also included.

## Railway

1. Create a New Project and deploy from the GitHub repository. The Dockerfile should be detected automatically.
2. Add `TT_ADMIN_PASS` and `TT_KITCHEN_PASS` as variables.
3. Add a volume and set Mount Path to `/data`.
4. Open Settings > Networking > Generate Domain, then complete Render step 6 above.

## VPS (Private Server)

```sh
sudo apt install docker.io git
git clone <your-repository> tableturn && cd tableturn
docker build -t tableturn .
docker run -d --name tableturn --restart unless-stopped -p 80:8080 -e PORT=8080 \
  -e TT_ADMIN_PASS='your-admin-password' -e TT_KITCHEN_PASS='your-kitchen-password' \
  -v /srv/tableturn-data:/data tableturn
```

For HTTPS, connect a domain and configure Caddy or Nginx as a reverse proxy. Caddy is the easier option.

## Parcel and Dine-in

- **Parcel:** Give customers the website link (`https://your-link/?mode=parcel`). This link opens the Parcel menu directly, so customers can order from home or outside.
- **Dine-in:** Open Admin > QR Codes > Generate > Print. Place each table's QR code on that table. The printed page also includes the table code. On the website, the customer selects Dine-in and scans or enters the code.
- Before printing table QR codes, always open the staff page using the **public HTTPS link**. Otherwise, the QR code may contain a localhost address.

## Customers and Login

- **New customer:** Scan the QR code > open the menu > Add items > Cart > select "New customer" > enter name, mobile number, and password. The account is created and the order is placed.
- **Existing customer:** Select "I have an account" > enter mobile number and password. Login is remembered for 30 days.
- If a customer forgets a password, an administrator can open Admin > **Customers** > Reset password and provide the temporary password to the customer.
- Passwords are hashed with PBKDF2. Plain passwords are not stored.
- After 5 incorrect password attempts, the customer or staff account is locked for 5 minutes.

## Card and Mobile-Wallet Payments

- After deployment, open Admin > **Payments** from the restaurant's `/staff.html` page. Configure the public HTTPS URL and Stripe currency. Set the Stripe account secret key and webhook signing secret on the server-side form.
- In the Stripe Dashboard, add the webhook endpoint shown by the form and subscribe to `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed`, and `refund.updated`. Test a payment with Stripe test keys first, then switch to production keys and a production webhook.
- For Easypaisa/JazzCash manual payments, set the owner's account name, number, and customer instructions. The customer submits a reference, and an Admin or Cashier verifies the amount and reference in the wallet statement before confirming the payment.
- API keys are persisted as plaintext in `data/tableturn.json`. Restrict access to the persistent volume and backups, and never place secrets in the repository or support chat. Confirm Stripe account availability and currency support with the merchant account. The app does not perform currency conversion.

## Hosting Multiple Restaurants

Set the `TT_PLATFORM_PASS` environment variable, which is used as the password for `platform.html`. Then open `https://YOUR-LINK/platform.html` to add each restaurant.

All restaurant data is stored under `/data/restaurants/`, so persistent disk storage must be mounted at `/data`.

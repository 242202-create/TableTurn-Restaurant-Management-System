# TableTurn - Online Hosting (Tareeqa B)

Server internet par 24/7 chalta hai, PC ki zaroorat nahi. QR codes ek fixed https link par chalte hain.

## Zaroori cheezein (har hosting par same)
| Cheez | Value |
|-------|-------|
| Build | `Dockerfile` (project folder mein maujood) |
| Port | Hosting khud `PORT` deti hai, app wahi use karti hai (kuch set nahi karna) |
| `TT_ADMIN_PASS` | Admin ka password (kam az kam 8 characters) - **zaroor set karein** |
| `TT_KITCHEN_PASS` | Kitchen ka password - **zaroor set karein** |
| `TT_STRIPE_SECRET_KEY` | Stripe secret key (optional; environment-based production secret) |
| `TT_STRIPE_WEBHOOK_SECRET` | Stripe webhook signing secret (optional) |
| `TT_STRIPE_PUBLIC_BASE_URL` | Public HTTPS site origin (optional) |
| `TT_STRIPE_CURRENCY` | 3-letter Stripe currency code (optional) |
| `TT_JAZZCASH_ACCOUNT_NAME/NUMBER/INSTRUCTIONS` | JazzCash merchant details (optional) |
| `TT_EASYPAISA_ACCOUNT_NAME/NUMBER/INSTRUCTIONS` | Easypaisa merchant details (optional) |
| Persistent disk / volume | Mount path: `/data` (is mein `tableturn.json` save hota hai) |
| Health check path | `/api/health` |

Agar `TT_ADMIN_PASS` / `TT_KITCHEN_PASS` set na hon to server har start par ek random temporary password banata hai
aur sirf hosting ke **Logs** mein dikhata hai (default `admin123` hosting par kabhi use nahi hota).

> Disk ke bagair data container restart/redeploy par ud jata hai (menu, orders, customer accounts sab). Viva demo ke liye theek hai,
> asli restaurant ke liye disk zaroori hai. Disk aksar paid plan mein hoti hai: apni hosting ka current plan/price khud check karein.

## Temporary access from mobile data / another Wi-Fi (Windows)
Same-Wi-Fi ke bahar website kholne ke liye server ko public Internet address chahiye. Testing/demo ke liye Cloudflare Tunnel use kar sakte hain; router par port forward karne ki zaroorat nahi.

1. PC par [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/) install karein.
2. Project folder mein `run-public.bat` par double-click karein. Enter karein do alag, strong passwords (kam az kam 12 characters).
3. Command window mein dikhne wala poora `https://....trycloudflare.com` address mobile data ya doosre Wi-Fi wale phone par kholein. Staff page ke liye usi address ke aakhir mein `/staff.html` lagayein; yahan se banaye gaye QR codes public address use karenge.

Quick Tunnel ka address temporary hota hai aur tunnel/server chalane wala PC on aur Internet se connected rehna chahiye. Link public taur par accessible hai—strong passwords rakhein, ise production/live restaurant ke liye na use karein, aur tunnel band karne par remote access khatam ho jayega. Data isi PC ke `data/tableturn.json` mein rehta hai. 24/7 aur stable address ke liye neeche hosting deployment use karein.

## Render (Docker)
1. Project ko GitHub par push karein (`out/` aur `data/tableturn.json` ignore ho jate hain).
2. Render > New > Web Service > apna repo chunein > Runtime: **Docker**.
3. Environment mein `TT_ADMIN_PASS` aur `TT_KITCHEN_PASS` daalein.
4. (Paid plan) Disks > Add Disk > Mount Path `/data`.
5. Health Check Path: `/api/health`. Deploy karein.
6. Milne wale link (`https://xxxx.onrender.com`) par `/staff.html` kholein > admin login > **QR Codes** tab > Generate > Print.
   (QR ka address wahi hoga jis se aap page khol rahe hain, isliye hamesha apne public link se staff page kholein.)
Optional: `render.yaml` Blueprint bhi diya hua hai.

## Railway
1. New Project > Deploy from GitHub repo (Dockerfile khud detect hoti hai).
2. Variables: `TT_ADMIN_PASS`, `TT_KITCHEN_PASS`.
3. Volume add karein, Mount Path `/data`.
4. Settings > Networking > Generate Domain. Phir upar wala step 6.

## VPS (apna server)
```
sudo apt install docker.io git
git clone <apka-repo> tableturn && cd tableturn
docker build -t tableturn .
docker run -d --name tableturn --restart unless-stopped -p 80:8080 -e PORT=8080 \
  -e TT_ADMIN_PASS='apka-admin-pass' -e TT_KITCHEN_PASS='apka-kitchen-pass' \
  -v /srv/tableturn-data:/data tableturn
```
HTTPS ke liye domain + Caddy/Nginx reverse proxy lagayein (Caddy sab se asaan hai).

## Parcel aur Dine-in
- **Parcel:** customers ko sirf website ka link dein (`https://apka-link/?mode=parcel`, ye link seedha parcel menu kholta hai). Ghar se order ho jata hai.
- **Dine-in:** Admin > QR Codes > Generate > Print. Har table par us table ka QR lagayein (QR ke neeche Table code bhi print hota hai). Customer website par Dine-in dabake scan kare ya code type kare.
- Table QR print karne se pehle hamesha apne **public https link** se staff page kholein, warna QR localhost ka ban jata hai.

## Customers aur login
- **Naya customer:** QR scan > menu > Add > Cart > "New customer" > naam, mobile, password > account ban jata hai aur order ho jata hai.
- **Purana customer:** "I have an account" > mobile + password > seedha login (30 din login rehta hai).
- Password bhool jaye to Admin > **Customers** > Reset password > temporary password customer ko bata dein.
- Password hash (PBKDF2) hota hai, asli password kahin save nahi hota.
- Galat password: 5 baar ke baad 5 minute ke liye lock (customer aur staff dono).

## Card aur mobile-wallet payments
- Deploy ke baad restaurant ke `/staff.html` par Admin > **Payments** kholein. Public HTTPS URL aur Stripe currency configure karein; Stripe account ke secret key aur webhook signing secret ko server-side form mein set karein.
- Stripe Dashboard mein form se dikhaya gaya webhook endpoint add karein aur `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.async_payment_failed`, `refund.updated` events subscribe karein. Pehle Stripe test keys ke saath test payment complete karein, phir production keys/webhook use karein.
- Easypaisa/JazzCash manual payments ke liye owner account name, number aur customer instructions set karein. Customer reference submit karega; Admin/Cashier ko wallet statement mein amount/reference verify karke payment confirm karni hogi.
- API keys `data/tableturn.json` mein plaintext persist hoti hain. Persistent volume/backups ka access restrict karein, aur secrets kabhi repository ya support chat mein na daalein. Stripe account availability aur currency support apne merchant account se confirm karein; app currency conversion nahi karti.


## Bohat se restaurants hosting par
Environment variable `TT_PLATFORM_PASS` set karein (platform.html ka password). Phir `https://AAPKA-LINK/platform.html` se har naye restaurant ko add karein. Sab restaurants ka data `/data/restaurants/` mein save hota hai, is liye disk (`/data`) zaroor lagayein.

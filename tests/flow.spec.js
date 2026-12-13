const { test, expect } = require('@playwright/test');

test('parcel checkout confirmation and refresh', async ({ page }) => {
  await page.goto('/index.html?mode=parcel');
  await expect(page.locator('#modeBadge')).toContainText('Parcel');
  await page.reload();
  await expect(page.locator('#modeBadge')).toContainText('Parcel');

  await page.click('#accBtn');
  await page.click('#tabSignup');
  const phone = '0319' + String(Date.now()).slice(-7);
  await page.fill('#aName', 'Playwright Test');
  await page.fill('#aPhone', phone);
  await page.fill('#aPass', 'test123');
  await page.fill('#aPass2', 'test123');
  await page.click('#authGo');
  await expect(page.locator('#accBtn')).toContainText('Playwright');

  const add = page.locator('[data-m][data-d="1"]').first();
  await add.click();
  await expect(page.locator('#cartBar')).toBeVisible();
  await page.click('#cartBtn');
  await expect(page.locator('#checkout')).toBeVisible();
  await page.click('#placeBtn');
  await expect(page.locator('#orderConfirm')).toBeVisible();
  await expect(page.locator('#confirmSummary')).toContainText('Parcel');
  await page.click('#confirmPlace');
  await expect(page.locator('#viewTrack')).toBeVisible();
  await expect(page.locator('#viewTrack')).toContainText('Parcel');
});

test('dine-in switch exposes table entry and invalid table QR stays at start', async ({ page }) => {
  await page.goto('/index.html');
  await page.click('#segDine');
  await expect(page.locator('#dinePanel')).toBeVisible();
  await expect(page.locator('#chooseDine')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('#dTable')).toBeVisible();
  await expect(page.locator('#dCode')).toBeVisible();

  await page.goto('/index.html?table=1&k=invalid');
  await expect(page.locator('#startErr')).toContainText('not valid');
  await expect(page.locator('#viewStart')).toBeVisible();
});

test('phone camera scanner opens with fake media permission', async ({ page }) => {
  await page.goto('/index.html');
  await page.click('#segDine');
  await expect(page.locator('#dinePanel')).toBeVisible();
  await page.click('#scanBtn');
  await expect(page.locator('#scanOv')).toBeVisible();
  await expect(page.locator('#scanTitle')).toHaveText('Scan table QR');
  await expect(page.locator('#scanVideo')).toBeVisible();
  await page.click('#scanClose');
  await expect(page.locator('#scanOv')).toBeHidden();
});

test('platform and printable QR pages show the complete parcel and dine-in flow', async ({ page }) => {
  await page.goto('/platform.html');
  await expect(page.locator('#login')).toBeVisible();
  await expect(page.locator('.platform-intro')).toContainText('restaurant network');

  await page.goto('/menu-qr.html');
  await expect(page.locator('.poster')).toContainText('Parcel');
  await expect(page.locator('.poster')).toContainText('Dine-in');
  await expect(page.locator('.poster')).toContainText('table number and code');
});

test('customer can switch between black and white themes and theme persists', async ({ page }) => {
  await page.goto('/index.html?mode=parcel');
  await page.click('.global-theme-switch [data-theme="dark"]');
  await expect(page.locator('body')).toHaveClass(/customer-theme-dark/);
  await expect(page.locator('.global-theme-switch [data-theme="dark"]')).toHaveAttribute('aria-pressed', 'true');
  await page.reload();
  await expect(page.locator('body')).toHaveClass(/customer-theme-dark/);
  await page.click('.global-theme-switch [data-theme="white"]');
  await expect(page.locator('body')).not.toHaveClass(/customer-theme-dark/);
  await expect(page.locator('body')).toHaveClass(/customer-theme-light/);
  await expect(page.locator('body')).not.toHaveClass(/menu-dark/);
  await expect(page.locator('.global-theme-switch [data-theme="white"]')).toHaveAttribute('aria-pressed', 'true');
});

test('theme switches globally across customer staff platform and printable QR', async ({ page }) => {
  await page.goto('/index.html?mode=parcel');
  await page.click('.global-theme-switch [data-theme="dark"]');
  await expect(page.locator('body')).toHaveAttribute('data-theme', 'dark');

  await page.goto('/platform.html');
  await expect(page.locator('body')).toHaveAttribute('data-theme', 'dark');
  await expect(page.locator('.top')).toBeVisible();

  await page.goto('/staff.html');
  await expect(page.locator('body')).toHaveAttribute('data-theme', 'dark');

  await page.goto('/menu-qr.html');
  await expect(page.locator('body')).toHaveAttribute('data-theme', 'dark');

  await page.click('.global-theme-switch [data-theme="white"]');
  await expect(page.locator('body')).toHaveAttribute('data-theme', 'white');
});

test('customer pamphlet and page surfaces switch completely', async ({ page }) => {
  await page.goto('/index.html?mode=parcel');
  await page.click('.global-theme-switch [data-theme="white"]');
  await expect(page.locator('body')).toHaveCSS('background-color', 'rgb(246, 242, 234)');
  await expect(page.locator('#pamphlet')).toHaveCSS('background-color', 'rgb(255, 253, 249)');

  await page.click('.global-theme-switch [data-theme="dark"]');
  await expect(page.locator('body')).toHaveCSS('background-color', 'rgb(20, 16, 18)');
  await expect(page.locator('#pamphlet')).toHaveCSS('background-color', 'rgb(29, 24, 26)');
  await expect(page.locator('#orderHead')).toHaveCSS('text-align', 'center');
});

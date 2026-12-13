const { test, expect } = require('@playwright/test');

test('Admin Payments shows a new customer refund request while the tab is open', async ({ page }) => {
  const base = new URL(process.env.TT_TEST_BASE_URL || 'http://127.0.0.1:8098').origin;
  const phone = '0397' + String(Date.now()).slice(-7);
  const [signupResponse, adminResponse, menuResponse] = await Promise.all([
    page.request.post(base + '/api/customer/signup', {
      data: {name: 'Refund Display Test', phone, password: 'test123'}
    }),
    page.request.post(base + '/api/login', {
      data: {username: 'admin', password: 'admin123'}
    }),
    page.request.get(base + '/api/menu')
  ]);
  expect(signupResponse.ok()).toBeTruthy();
  expect(adminResponse.ok()).toBeTruthy();
  const customer = await signupResponse.json();
  const admin = await adminResponse.json();
  const menu = await menuResponse.json();
  const customerHeaders = {Authorization: 'Bearer ' + customer.token};
  const adminHeaders = {Authorization: 'Bearer ' + admin.token};

  const orderResponse = await page.request.post(base + '/api/orders', {
    headers: customerHeaders,
    data: {type: 'PARCEL', paymentMethod: 'CASH', items: [{itemId: menu[0].id, qty: 1}]}
  });
  expect(orderResponse.ok()).toBeTruthy();
  const order = await orderResponse.json();
  const paymentResponse = await page.request.post(base + '/api/staff/orders/' + order.id + '/pay', {
    headers: adminHeaders,
    data: {received: order.total}
  });
  expect(paymentResponse.ok()).toBeTruthy();

  const adminPage = await page.context().newPage();
  await adminPage.goto('/staff.html');
  await adminPage.evaluate(({token, user}) => {
    sessionStorage.setItem('tt_token', token);
    sessionStorage.setItem('tt_role', 'ADMIN');
    sessionStorage.setItem('tt_user', user);
  }, {token: admin.token, user: admin.user});
  await adminPage.reload();
  await adminPage.click('.tab[data-t="payments"]');
  await expect(adminPage.locator('#paymentCards')).toContainText("Today's revenue");

  const refundResponse = await page.request.post(base + '/api/customer/refunds', {
    headers: customerHeaders,
    data: {orderId: order.id, amount: order.total, reason: 'Please refund this order'}
  });
  expect(refundResponse.ok()).toBeTruthy();
  const refund = await refundResponse.json();
  expect(refund.status).toBe('PENDING');
  await expect(adminPage.locator('#refundRows')).toContainText(refund.id, {timeout: 10000});
  await expect(adminPage.locator('#refundRows')).toContainText('Approve refund');

  await adminPage.close();
});

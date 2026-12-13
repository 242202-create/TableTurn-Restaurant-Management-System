const { test, expect } = require('@playwright/test');

test('customer refund, verified feedback, restaurant chat and staff reply work end to end', async ({ page }) => {
  const base = new URL(process.env.TT_TEST_BASE_URL || 'http://127.0.0.1:8098').origin;
  const phone = '0388' + String(Date.now()).slice(-7);
  const signup = await page.request.post(base + '/api/customer/signup', {
    data: {name: 'Feature Test Customer', phone, password: 'test123'}
  });
  expect(signup.ok()).toBeTruthy();
  const customer = await signup.json();
  const auth = {Authorization: 'Bearer ' + customer.token};
  await page.addInitScript(token => localStorage.setItem('tt_ctoken', token), customer.token);

  const [menuResponse, adminResponse] = await Promise.all([
    page.request.get(base + '/api/menu'),
    page.request.post(base + '/api/login', {data: {username: 'admin', password: 'admin123'}})
  ]);
  const menu = await menuResponse.json();
  const admin = await adminResponse.json();
  const adminHeaders = {Authorization: 'Bearer ' + admin.token};
  const orderResponse = await page.request.post(base + '/api/orders', {
    headers: auth,
    data: {type: 'PARCEL', paymentMethod: 'CASH', items: [{itemId: menu[0].id, qty: 1}]}
  });
  const order = await orderResponse.json();
  expect(orderResponse.ok()).toBeTruthy();
  await page.request.post(base + '/api/staff/orders/' + order.id + '/pay', {
    headers: adminHeaders, data: {received: order.total}
  });

  page.on('dialog', dialog => dialog.accept(dialog.message().startsWith('Refund amount') ? String(order.total) : 'Browser test refund'));
  await page.goto('/index.html?mode=parcel');
  await expect(page.locator('#modeBadge')).toContainText('Parcel');
  await page.click('#myOrderBtn');
  await page.locator(`[data-o="${order.id}"]`).click();
  await expect(page.locator('#requestCustomerRefund')).toBeVisible();
  await page.click('#requestCustomerRefund');
  await expect(page.locator('#viewTrack')).toContainText('PENDING');
  const etaCard = page.locator('#viewTrack .eta');
  await expect(etaCard).toBeVisible();
  await page.click('.global-theme-switch [data-theme="dark"]');
  await expect(etaCard).toHaveCSS('background-color', 'rgb(46, 37, 23)');
  await expect(etaCard).toHaveCSS('color', 'rgb(243, 230, 204)');
  await expect(etaCard.locator('.small')).toHaveCSS('color', 'rgb(205, 182, 138)');
  await page.click('.global-theme-switch [data-theme="white"]');
  await expect(etaCard).toHaveCSS('background-color', 'rgb(245, 236, 217)');
  for (const status of ['ACCEPTED', 'PREPARING', 'READY']) {
    await page.request.post(base + '/api/staff/orders/' + order.id + '/status', {
      headers: adminHeaders, data: {status}
    });
  }
  await page.reload();
  await expect(page.locator('#modeBadge')).toContainText('Parcel');
  await page.click('#myOrderBtn');
  await page.locator(`[data-o="${order.id}"]`).click();

  const refundResponse = await page.request.get(base + '/api/customer/refunds', {headers: auth});
  const refund = await refundResponse.json();
  const requestedRefund = refund.find(row => row.orderId === order.id);
  expect(requestedRefund).toBeTruthy();
  await page.request.post(base + '/api/admin/refunds/' + requestedRefund.id + '/process', {
    headers: adminHeaders, data: {action: 'APPROVE', reason: 'Reviewed'}
  });
  await page.request.post(base + '/api/admin/refunds/' + requestedRefund.id + '/process', {
    headers: adminHeaders, data: {action: 'COMPLETE'}
  });

  await page.locator(`#foodFeedback-${menu[0].id} [data-field="review"]`).fill('Fresh and delicious');
  await page.locator(`[data-food-feedback="${menu[0].id}"]`).click();
  await expect(page.locator('#viewTrack')).toContainText('rated 5/5');

  await page.fill('#serviceReview', 'Friendly service');
  await page.click('#serviceFeedback');
  await expect(page.locator('#viewTrack')).toContainText('Restaurant service feedback submitted · 5/5');

  await page.selectOption('#staffDepartment', {label: 'Kitchen Staff / Chef'});
  await page.fill('#staffReview', 'The kitchen handled the order carefully');
  await page.click('#staffFeedback');
  await expect(page.locator('#viewTrack')).toContainText('KITCHEN STAFF / CHEF: 5/5');

  await page.click('#orderChat');
  await page.selectOption('#chatDepartment', 'FOOD');
  await page.fill('#chatMessage', 'Question about the food');
  await page.click('#chatSend');
  await expect(page.locator('#viewChat')).toContainText('Question about the food');
  const chats = await (await page.request.get(base + '/api/staff/chats', {headers: adminHeaders})).json();
  const conversation = chats.find(row => row.orderId === order.id);
  expect(conversation).toBeTruthy();
  await expect(page.locator('#viewChat')).toContainText('Question about the food');
  await page.request.post(base + '/api/chat/' + conversation.id + '/messages', {
    headers: adminHeaders, data: {message: 'Thanks for contacting us'}
  });
  await expect(page.locator('#viewChat')).toContainText('Thanks for contacting us', {timeout: 5000});

  const ownerName = 'owner' + String(Date.now()).slice(-8);
  const ownerCreated = await page.request.post(base + '/api/admin/staff', {
    headers: adminHeaders, data: {username: ownerName, role: 'OWNER', password: 'owner123'}
  });
  expect(ownerCreated.ok()).toBeTruthy();
  const ownerLogin = await page.request.post(base + '/api/login', {
    data: {username: ownerName, password: 'owner123'}
  });
  const ownerSession = await ownerLogin.json();
  expect(ownerSession.role).toBe('OWNER');
  await page.goto('/staff.html');
  await page.evaluate(({token, role, user}) => {
    sessionStorage.setItem('tt_token', token);
    sessionStorage.setItem('tt_role', role);
    sessionStorage.setItem('tt_user', user);
  }, {token:ownerSession.token, role:ownerSession.role, user:ownerSession.user});
  await page.reload();
  await expect(page.locator('#t_owner')).toBeVisible();
  await expect(page.locator('#ownerRestaurant')).not.toBeEmpty();
  await expect(page.locator('#ownerFeedbackCount')).toHaveText('3');
  await expect(page.locator('#ownerChatCount')).toHaveText('1');
  await expect(page.locator('.tab[data-t="owner"]')).toContainText('Owner dashboard');
  await expect(page.locator('.tab[data-t="feedback"]')).toContainText('Feedback');
  await expect(page.locator('.tab[data-t="chats"]')).toContainText('Customer chats');

  await page.click('.global-theme-switch [data-theme="white"]');
  await page.click('.tab[data-t="feedback"]');
  const feedbackCard = page.locator('#feedbackRows > .card').first();
  await expect(feedbackCard).toBeVisible();
  await expect(feedbackCard).toHaveCSS('background-color', 'rgb(255, 253, 249)');
  await expect(feedbackCard).toHaveCSS('border-top-color', 'rgb(231, 223, 210)');
  const feedbackStatus = feedbackCard.locator('.pill').first();
  await expect(feedbackStatus).toHaveText('OPEN');
  await expect(feedbackStatus).toHaveCSS('background-color', 'rgb(246, 233, 204)');
  await expect(feedbackStatus).toHaveCSS('color', 'rgb(107, 74, 14)');
  await expect(feedbackCard.locator('.pill').nth(1)).toHaveText('5/5 ★');
  await expect(feedbackCard.locator('.pill').nth(1)).toHaveCSS('color', 'rgb(31, 26, 23)');
  await page.click('.global-theme-switch [data-theme="dark"]');
  await expect(feedbackCard).toHaveCSS('background-color', 'rgb(29, 24, 26)');
  await expect(feedbackStatus).toHaveCSS('color', 'rgb(240, 212, 154)');
  await page.click('.global-theme-switch [data-theme="white"]');

  await page.click('.tab[data-t="chats"]');
  const conversationCard = page.locator('#staffChatRows > .card').first();
  await expect(conversationCard).toBeVisible();
  await expect(conversationCard).toHaveCSS('background-color', 'rgb(255, 253, 249)');
  await expect(page.locator('#staffChatRows .pill').first()).toHaveCSS('color', 'rgb(31, 26, 23)');
  await expect(page.locator('#staffChatRows .msg.info').first()).toHaveCSS('background-color', 'rgb(245, 236, 217)');
  await expect(page.locator('#staffChatRows .msg.good').first()).toHaveCSS('background-color', 'rgb(230, 240, 233)');
});

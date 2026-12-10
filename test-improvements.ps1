$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

javac -encoding UTF-8 -d out (Get-ChildItem 'src\main\java\tableturn\*.java' | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed' }

$server = Start-Process -FilePath 'java' -ArgumentList '-cp','out','tableturn.Main','8099' -PassThru -WindowStyle Hidden
try {
    for ($i = 0; $i -lt 30; $i++) {
        try { Invoke-RestMethod -Uri 'http://localhost:8099/api/health' -TimeoutSec 2 | Out-Null; break } catch { Start-Sleep -Milliseconds 300 }
    }

    $checks = @()
    $checks += [pscustomobject]@{Name='Customer page'; Ok=((Invoke-WebRequest -Uri 'http://localhost:8099/index.html' -UseBasicParsing).StatusCode -eq 200)}
    $checks += [pscustomobject]@{Name='Staff page'; Ok=((Invoke-WebRequest -Uri 'http://localhost:8099/staff.html' -UseBasicParsing).StatusCode -eq 200)}
    $checks += [pscustomobject]@{Name='Config API'; Ok=((Invoke-RestMethod -Uri 'http://localhost:8099/api/config').restaurantName.Length -gt 0)}
    $menu = Invoke-RestMethod -Uri 'http://localhost:8099/api/menu'
    $checks += [pscustomobject]@{Name='Menu API'; Ok=($menu -is [System.Collections.IEnumerable])}
    $parcelPage = Invoke-WebRequest -Uri 'http://localhost:8099/index.html?mode=parcel' -UseBasicParsing
    $checks += [pscustomobject]@{Name='Parcel route'; Ok=($parcelPage.Content.Length -gt 1000)}

    try { Invoke-RestMethod -Uri 'http://localhost:8099/api/table?no=1&k=invalid' -TimeoutSec 5 | Out-Null; $invalidTable=$false }
    catch { $invalidTable=$true }
    $checks += [pscustomobject]@{Name='Invalid table QR rejected'; Ok=$invalidTable}

    try {
        Invoke-RestMethod -Headers @{'X-Restaurant'='does-not-exist'} -Uri 'http://localhost:8099/api/table?no=1&k=invalid' -TimeoutSec 5 | Out-Null
        $wrongRestaurant=$false
    } catch { $wrongRestaurant=$true }
    $checks += [pscustomobject]@{Name='Wrong restaurant rejected'; Ok=$wrongRestaurant}

    $adminLogin = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body '{"username":"admin","password":"admin123"}' -Uri 'http://localhost:8099/api/login'
    $adminHeaders = @{Authorization='Bearer '+$adminLogin.token}
    $tableKeys = Invoke-RestMethod -Headers $adminHeaders -Uri 'http://localhost:8099/api/admin/qr'
    $checks += [pscustomobject]@{Name='Table keys generated'; Ok=($tableKeys.tables.Count -ge 1)}

    $phone = '0399' + (Get-Random -Minimum 1000000 -Maximum 9999999).ToString()
    $signupBody = @{name='Automated Browser Test'; phone=$phone; password='test123'} | ConvertTo-Json
    $customer = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body $signupBody -Uri 'http://localhost:8099/api/customer/signup'
    $customerHeaders = @{Authorization='Bearer '+$customer.token}
    $menu = Invoke-RestMethod -Uri 'http://localhost:8099/api/menu'
    $first = $menu | Select-Object -First 1

    $parcelBody = @{type='PARCEL'; paymentMethod='CASH'; items=@(@{itemId=$first.id;qty=1})} | ConvertTo-Json -Depth 5
    $parcelOrder = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $parcelBody -Uri 'http://localhost:8099/api/orders'
    $checks += [pscustomobject]@{Name='Parcel cash order'; Ok=(($parcelOrder.type -eq 'PARCEL') -and ($parcelOrder.paymentStatus -eq 'UNPAID'))}

    $payBody = @{received=$parcelOrder.total} | ConvertTo-Json
    $paidParcel = Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $payBody -Uri ('http://localhost:8099/api/staff/orders/'+$parcelOrder.id+'/pay')
    $checks += [pscustomobject]@{Name='Cash payment confirmed'; Ok=($paidParcel.paymentStatus -eq 'PAID')}

    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body '{"restaurantName":"Test Restaurant","tables":10,"taxPercent":5,"ownerPhone":"03000000001","supportPhone":"03000000002","kitchenPhone":"03000000003","servicePhone":"03000000004"}' -Uri 'http://localhost:8099/api/admin/settings' | Out-Null
    $contacts = Invoke-RestMethod -Uri 'http://localhost:8099/api/config'
    $checks += [pscustomobject]@{Name='Restaurant-specific contact settings'; Ok=($contacts.ownerPhone -eq '03000000001' -and $contacts.supportPhone -eq '03000000002' -and $contacts.kitchenPhone -eq '03000000003' -and $contacts.servicePhone -eq '03000000004')}

    foreach ($status in @('ACCEPTED','PREPARING','READY')) {
        Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body (@{status=$status} | ConvertTo-Json) -Uri ('http://localhost:8099/api/staff/orders/'+$parcelOrder.id+'/status') | Out-Null
    }
    $foodFeedback = @{
        orderId=$parcelOrder.id; type='FOOD'; itemId=$first.id; rating=5; quality=4; taste=5;
        quantity=4; presentation=5; price=4; review='Verified food review'
    } | ConvertTo-Json
    $savedFeedback = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $foodFeedback -Uri 'http://localhost:8099/api/customer/feedback'
    $checks += [pscustomobject]@{Name='Verified restaurant food feedback'; Ok=($savedFeedback.restaurant -eq 'Test Restaurant' -and $savedFeedback.orderId -eq $parcelOrder.id -and $savedFeedback.itemName -eq $first.name -and $savedFeedback.quality -eq 4)}
    $verifiedFeedback = Invoke-RestMethod -Headers $adminHeaders -Uri 'http://localhost:8099/api/staff/feedback'
    $checks += [pscustomobject]@{Name='Admin feedback dashboard'; Ok=($verifiedFeedback.Count -ge 1 -and $verifiedFeedback[0].restaurant -eq 'Test Restaurant')}
    $feedbackAction = @{status='IN_REVIEW'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $feedbackAction -Uri ('http://localhost:8099/api/staff/feedback/'+$savedFeedback.id+'/status') | Out-Null
    $feedbackReply = @{reply='We reviewed your note and addressed it.'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $feedbackReply -Uri ('http://localhost:8099/api/staff/feedback/'+$savedFeedback.id+'/reply') | Out-Null
    $customerFeedbackList = Invoke-RestMethod -Headers $customerHeaders -Uri 'http://localhost:8099/api/customer/feedback'
    $checks += [pscustomobject]@{Name='Feedback action and customer reply'; Ok=($customerFeedbackList[0].status -eq 'IN_REVIEW' -and $customerFeedbackList[0].reply -eq 'We reviewed your note and addressed it.')}

    $foodChatBody = @{department='FOOD'; orderId=$parcelOrder.id; message='Question for kitchen'} | ConvertTo-Json
    $foodChat = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $foodChatBody -Uri 'http://localhost:8099/api/chat'
    $kitchenLogin = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body '{"username":"kitchen","password":"kitchen123"}' -Uri 'http://localhost:8099/api/login'
    $kitchenHeaders = @{Authorization='Bearer '+$kitchenLogin.token}
    $kitchenChats = Invoke-RestMethod -Headers $kitchenHeaders -Uri 'http://localhost:8099/api/staff/chats'
    $checks += [pscustomobject]@{Name='Role-filtered kitchen chat access'; Ok=($kitchenChats.Count -eq 1 -and $kitchenChats[0].id -eq $foodChat.id -and $kitchenChats[0].department -eq 'KITCHEN')}
    $chatReply = @{message='Kitchen has replied'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $kitchenHeaders -ContentType 'application/json' -Body $chatReply -Uri ('http://localhost:8099/api/chat/'+$foodChat.id+'/messages') | Out-Null
    $customerChats = Invoke-RestMethod -Headers $customerHeaders -Uri 'http://localhost:8099/api/chat'
    $checks += [pscustomobject]@{Name='Saved customer chat and staff reply'; Ok=($customerChats[0].messages.Count -eq 2 -and $customerChats[0].messages[1].text -eq 'Kitchen has replied')}

    $liveRevision = (Invoke-RestMethod -Headers $customerHeaders -Uri 'http://localhost:8099/api/events?since=-1&wait=0').revision
    Add-Type -AssemblyName System.Net.Http
    $liveClient = New-Object System.Net.Http.HttpClient
    $liveClient.DefaultRequestHeaders.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue('Bearer', $customer.token)
    try {
        $liveTask = $liveClient.GetAsync('http://localhost:8099/api/events?since='+$liveRevision+'&wait=10000')
        Start-Sleep -Milliseconds 200
        $liveMessage = @{message='Live update event test'} | ConvertTo-Json
        Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $liveMessage -Uri ('http://localhost:8099/api/chat/'+$foodChat.id+'/messages') | Out-Null
        $liveResponse = $liveTask.GetAwaiter().GetResult()
        $liveEvent = $liveResponse.Content.ReadAsStringAsync().GetAwaiter().GetResult() | ConvertFrom-Json
        $checks += [pscustomobject]@{Name='Immediate authenticated live-update event'; Ok=($liveEvent.changed -and $liveEvent.revision -gt $liveRevision)}
    } finally { $liveClient.Dispose() }

    $ownerAccount = @{username='restaurantowner'; password='test123'; role='OWNER'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $ownerAccount -Uri 'http://localhost:8099/api/admin/staff' | Out-Null
    $ownerLogin = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body '{"username":"restaurantowner","password":"test123"}' -Uri 'http://localhost:8099/api/login'
    $ownerHeaders = @{Authorization='Bearer '+$ownerLogin.token}
    $ownerFeedback = Invoke-RestMethod -Headers $ownerHeaders -Uri 'http://localhost:8099/api/staff/feedback'
    $ownerChats = Invoke-RestMethod -Headers $ownerHeaders -Uri 'http://localhost:8099/api/staff/chats'
    $checks += [pscustomobject]@{Name='Dedicated owner role dashboard data'; Ok=($ownerLogin.role -eq 'OWNER' -and $ownerFeedback.Count -ge 1 -and $ownerChats.Count -ge 1)}
    try {
        Invoke-RestMethod -Headers $ownerHeaders -Uri 'http://localhost:8099/api/admin/refunds' | Out-Null
        $ownerCannotAdministerRefunds=$false
    } catch { $ownerCannotAdministerRefunds=$true }
    $checks += [pscustomobject]@{Name='Owner role does not gain admin refund privileges'; Ok=$ownerCannotAdministerRefunds}

    $platformLogin = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body '{"password":"admin123"}' -Uri 'http://localhost:8099/api/platform/login'
    $platformHeaders = @{Authorization='Bearer '+$platformLogin.token}
    $restaurantSlug = 'owner-test-' + (Get-Random -Minimum 10000 -Maximum 99999)
    $newRestaurant = @{name='Owner Role Test'; slug=$restaurantSlug; adminUser='newowner'; adminPass='owner123'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $platformHeaders -ContentType 'application/json' -Body $newRestaurant -Uri 'http://localhost:8099/api/platform/restaurants' | Out-Null
    $newRestaurantOwner = Invoke-RestMethod -Method POST -Headers @{'X-Restaurant'=$restaurantSlug} -ContentType 'application/json' -Body '{"username":"newowner","password":"owner123"}' -Uri 'http://localhost:8099/api/login'
    $checks += [pscustomobject]@{Name='New restaurant is provisioned with dedicated owner login'; Ok=($newRestaurantOwner.role -eq 'OWNER')}

    $refundBody = @{orderId=$parcelOrder.id; amount=$parcelOrder.total; reason='Customer requested refund'} | ConvertTo-Json
    $refundRequest = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $refundBody -Uri 'http://localhost:8099/api/customer/refunds'
    $approveBody = @{action='APPROVE'; reason='Approved after review'} | ConvertTo-Json
    $approvedRefund = Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $approveBody -Uri ('http://localhost:8099/api/admin/refunds/'+$refundRequest.id+'/process')
    $checks += [pscustomobject]@{Name='Admin refund approval audit'; Ok=($approvedRefund.status -eq 'APPROVED' -and $approvedRefund.admin -eq 'admin' -and $approvedRefund.decisionAt -gt 0 -and $approvedRefund.decisionReason -eq 'Approved after review')}
    $completeBody = @{action='COMPLETE'} | ConvertTo-Json
    $completedRefund = Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $completeBody -Uri ('http://localhost:8099/api/admin/refunds/'+$refundRequest.id+'/process')
    $customerRefunds = Invoke-RestMethod -Headers $customerHeaders -Uri 'http://localhost:8099/api/customer/refunds'
    $checks += [pscustomobject]@{Name='Customer refund processing and status'; Ok=($completedRefund.status -eq 'REFUNDED' -and $customerRefunds[0].status -eq 'REFUNDED')}
    $refundNotice = Invoke-RestMethod -Headers $customerHeaders -Uri 'http://localhost:8099/api/customer/notifications'
    $checks += [pscustomobject]@{Name='Customer refund notification'; Ok=(@($refundNotice | Where-Object {$_.type -eq 'REFUND' -and $_.id -eq $refundRequest.id -and $_.status -eq 'REFUNDED'}).Count -eq 1)}

    $secondOrder = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $parcelBody -Uri 'http://localhost:8099/api/orders'
    $secondPay = @{received=$secondOrder.total} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $secondPay -Uri ('http://localhost:8099/api/staff/orders/'+$secondOrder.id+'/pay') | Out-Null
    $secondRefundBody = @{orderId=$secondOrder.id; amount=$secondOrder.total; reason='Duplicate payment'} | ConvertTo-Json
    $secondRefund = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $secondRefundBody -Uri 'http://localhost:8099/api/customer/refunds'
    try {
        Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body '{"action":"REJECT","reason":""}' -Uri ('http://localhost:8099/api/admin/refunds/'+$secondRefund.id+'/process') | Out-Null
        $emptyRejectBlocked=$false
    } catch { $emptyRejectBlocked=$true }
    $stillPending = Invoke-RestMethod -Headers $adminHeaders -Uri 'http://localhost:8099/api/admin/refunds'
    $checks += [pscustomobject]@{Name='Refund rejection requires reason without state mutation'; Ok=($emptyRejectBlocked -and ($stillPending | Where-Object {$_.id -eq $secondRefund.id}).status -eq 'PENDING')}
    $rejectBody = @{action='REJECT'; reason='Transfer could not be verified'} | ConvertTo-Json
    $rejectedRefund = Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $rejectBody -Uri ('http://localhost:8099/api/admin/refunds/'+$secondRefund.id+'/process')
    $checks += [pscustomobject]@{Name='Refund rejection and customer reason'; Ok=($rejectedRefund.status -eq 'REJECTED' -and $rejectedRefund.decisionReason -eq 'Transfer could not be verified')}

    $dinTable = $tableKeys.tables | Select-Object -First 1
    $dineBody = @{type='DINE_IN'; table=$dinTable.table; tableKey=$dinTable.key; paymentMethod='CASH'; items=@(@{itemId=$first.id;qty=1})} | ConvertTo-Json -Depth 5
    $dineOrder = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $dineBody -Uri 'http://localhost:8099/api/orders'
    $checks += [pscustomobject]@{Name='Valid dine-in table order'; Ok=(($dineOrder.type -eq 'DINE_IN') -and ($dineOrder.table -eq $dinTable.table.ToString()))}

    $merchantBody = @{
        JAZZCASH_ACCOUNT_NAME='Test Account'; JAZZCASH_ACCOUNT_NUMBER='03001234567'; JAZZCASH_INSTRUCTIONS='Test wallet transfer';
        EASYPAISA_ACCOUNT_NAME='Test Account'; EASYPAISA_ACCOUNT_NUMBER='03111234567'; EASYPAISA_INSTRUCTIONS='Test wallet transfer'
    } | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $merchantBody -Uri 'http://localhost:8099/api/admin/merchant' | Out-Null
    Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body '{"method":"JAZZCASH","enabled":true}' -Uri 'http://localhost:8099/api/admin/payment-methods' | Out-Null

    $walletBody = @{type='PARCEL'; paymentMethod='JAZZCASH'; items=@(@{itemId=$first.id;qty=1})} | ConvertTo-Json -Depth 5
    $walletOrder = Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $walletBody -Uri 'http://localhost:8099/api/orders'
    $refBody = @{reference='TEST-WALLET-12345'} | ConvertTo-Json
    Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $refBody -Uri ('http://localhost:8099/api/orders/'+$walletOrder.id+'/payment-reference') | Out-Null
    $verifyBody = @{status='PAID'; reference='TEST-WALLET-12345'} | ConvertTo-Json
    $walletPaid = Invoke-RestMethod -Method POST -Headers $adminHeaders -ContentType 'application/json' -Body $verifyBody -Uri ('http://localhost:8099/api/staff/orders/'+$walletOrder.id+'/payment')
    $checks += [pscustomobject]@{Name='Wallet reference staff verification'; Ok=($walletPaid.paymentStatus -eq 'PAID')}

    $stripeBody = @{type='PARCEL'; paymentMethod='DEBIT_CARD'; items=@(@{itemId=$first.id;qty=1})} | ConvertTo-Json -Depth 5
    try {
        Invoke-RestMethod -Method POST -Headers $customerHeaders -ContentType 'application/json' -Body $stripeBody -Uri 'http://localhost:8099/api/orders' | Out-Null
        $stripeDisabled=$false
    } catch {
        $stripeDisabled=$true
    }
    $checks += [pscustomobject]@{Name='Unconfigured Stripe payment blocked'; Ok=$stripeDisabled}

    $failed = $checks | Where-Object { -not $_.Ok }
    $checks | ForEach-Object { Write-Output ('{0}: {1}' -f $_.Name, $(if($_.Ok){'PASS'}else{'FAIL'})) }
    if ($failed) { throw (($failed.Name -join ', ') + ' failed') }
} finally {
    if ($server -and !$server.HasExited) { Stop-Process -Id $server.Id -Force }
}

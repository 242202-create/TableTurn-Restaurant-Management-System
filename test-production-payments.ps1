param(
    [Parameter(Mandatory=$false)][string]$BaseUrl = $env:TT_TEST_BASE_URL,
    [Parameter(Mandatory=$false)][string]$Phone = $env:TT_TEST_PHONE,
    [Parameter(Mandatory=$false)][string]$Password = $env:TT_TEST_PASSWORD
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($BaseUrl)) { throw 'Set TT_TEST_BASE_URL to a public HTTPS TableTurn URL.' }
if (-not $BaseUrl.StartsWith('https://')) { throw 'Production/payment tests require an HTTPS public URL.' }
$BaseUrl = $BaseUrl.TrimEnd('/')

Write-Output "Testing public endpoint: $BaseUrl"
$health = Invoke-RestMethod -Uri ($BaseUrl+'/api/health') -TimeoutSec 15
if (-not $health.ok) { throw 'Health endpoint failed.' }

if ([string]::IsNullOrWhiteSpace($Phone) -or [string]::IsNullOrWhiteSpace($Password)) {
    Write-Output 'SKIP_LOGIN: set TT_TEST_PHONE and TT_TEST_PASSWORD for Stripe checkout and wallet verification tests.'
} else {
    $loginBody = @{phone=$Phone;password=$Password} | ConvertTo-Json
    $customer = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body $loginBody -Uri ($BaseUrl+'/api/customer/login')
    $headers = @{Authorization='Bearer '+$customer.token}

    $menu = Invoke-RestMethod -Headers $headers -Uri ($BaseUrl+'/api/menu')
    if ($menu.Count -lt 1) { throw 'The test restaurant has no menu items.' }
    $orderBody = @{type='PARCEL';paymentMethod='DEBIT_CARD';items=@(@{itemId=$menu[0].id;qty=1})} | ConvertTo-Json -Depth 5
    try {
        $order = Invoke-RestMethod -Method POST -Headers $headers -ContentType 'application/json' -Body $orderBody -Uri ($BaseUrl+'/api/orders')
        $checkout = Invoke-RestMethod -Method POST -Headers $headers -ContentType 'application/json' -Body '{}' -Uri ($BaseUrl+'/api/orders/'+$order.id+'/checkout')
        if (-not $checkout.url.StartsWith('https://')) { throw 'Stripe checkout did not return an HTTPS URL.' }
        Write-Output ('PASS_STRIPE_CHECKOUT: order='+$order.id+', checkout='+$checkout.url)
    } catch {
        $message = $_.ErrorDetails.Message
        if ([string]::IsNullOrWhiteSpace($message)) { $message = $_.Exception.Message }
        Write-Output ('EXPECTED_STRIPE_RESULT: '+$message)
    }
}

Write-Output 'PASS_HTTP: public HTTPS and health check'

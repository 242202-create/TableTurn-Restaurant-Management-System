param(
    [Parameter(Mandatory=$false)][string]$BaseUrl = $env:TT_TEST_BASE_URL,
    [Parameter(Mandatory=$false)][string]$Phone = $env:TT_TEST_PHONE,
    [Parameter(Mandatory=$false)][string]$Password = $env:TT_TEST_PASSWORD
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($BaseUrl)) { throw 'Set TT_TEST_BASE_URL to a public HTTPS TableTurn URL.' }
$parsedBaseUrl = $null
if (-not [Uri]::TryCreate($BaseUrl, [UriKind]::Absolute, [ref]$parsedBaseUrl) -or
    $parsedBaseUrl.Scheme -ine 'https' -or $parsedBaseUrl.IsLoopback) {
    throw 'Production/payment tests require a valid public HTTPS URL.'
}
$BaseUrl = $parsedBaseUrl.AbsoluteUri.TrimEnd('/')

Write-Output "Testing public endpoint: $BaseUrl"
$health = Invoke-RestMethod -Uri ($BaseUrl+'/api/health') -TimeoutSec 15
if ($null -eq $health -or -not $health.ok) { throw 'Health endpoint failed.' }

if ([string]::IsNullOrWhiteSpace($Phone) -or [string]::IsNullOrWhiteSpace($Password)) {
    Write-Output 'SKIP_LOGIN: set TT_TEST_PHONE and TT_TEST_PASSWORD to test Stripe Checkout. Wallet receipt verification must be performed manually.'
} else {
    $loginBody = @{phone=$Phone;password=$Password} | ConvertTo-Json -Compress
    $customer = Invoke-RestMethod -Method POST -ContentType 'application/json' -Body $loginBody -Uri ($BaseUrl+'/api/customer/login') -TimeoutSec 30
    if ([string]::IsNullOrWhiteSpace([string]$customer.token)) {
        throw 'Customer login succeeded without returning a session token.'
    }
    $headers = @{Authorization='Bearer '+$customer.token}

    $menu = @(Invoke-RestMethod -Headers $headers -Uri ($BaseUrl+'/api/menu') -TimeoutSec 30)
    if ($menu.Count -lt 1 -or $null -eq $menu[0].id) {
        throw 'The test restaurant has no usable menu items.'
    }
    $orderBody = @{type='PARCEL';paymentMethod='DEBIT_CARD';items=@(@{itemId=$menu[0].id;qty=1})} | ConvertTo-Json -Depth 5 -Compress
    $order = Invoke-RestMethod -Method POST -Headers $headers -ContentType 'application/json' -Body $orderBody -Uri ($BaseUrl+'/api/orders') -TimeoutSec 30
    if ($null -eq $order -or $null -eq $order.id) { throw 'Order creation did not return an order ID.' }

    $checkout = Invoke-RestMethod -Method POST -Headers $headers -ContentType 'application/json' -Body '{}' -Uri ($BaseUrl+'/api/orders/'+$order.id+'/checkout') -TimeoutSec 30
    $checkoutUri = $null
    if (-not [Uri]::TryCreate([string]$checkout.url, [UriKind]::Absolute, [ref]$checkoutUri) -or
        $checkoutUri.Scheme -ine 'https') {
        throw 'Stripe checkout did not return a valid HTTPS URL.'
    }
    Write-Output ('PASS_STRIPE_CHECKOUT: order='+$order.id+', checkout host='+$checkoutUri.Host)
}

Write-Output 'PASS_HTTP: public HTTPS and health check'

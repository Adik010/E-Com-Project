param(
    [string]$BaseUrl = "http://localhost:8080",
    [Parameter(Mandatory=$true)][long]$VariantId
)
$ErrorActionPreference = "Stop"
function Assert-True($condition, $message) {
    if (-not $condition) { throw $message }
}
$base = $BaseUrl.TrimEnd('/')
$catalogue = Invoke-RestMethod "$base/api/v1/product/catalogue"
$variant = (Invoke-RestMethod "$base/api/v1/product/variants/$VariantId").data
Assert-True ($variant.active -and $variant.availableQuantity -ge 2) "Seed an active variant with at least two units"
$uuid = $null
try {
    $body = @{variantId=$VariantId; quantity=1; price=0.01} | ConvertTo-Json
    $response = Invoke-WebRequest -Method Post -Uri "$base/api/v1/cart/add" -ContentType "application/json" -Body $body
    $uuid = [string]($response.Headers["X-CART-ID"] | Select-Object -First 1)
    Assert-True (-not [string]::IsNullOrWhiteSpace($uuid)) "Missing cart ID"
    $cart = $response.Content | ConvertFrom-Json
    Assert-True ($cart.items.Count -eq 1) "Expected one item"
    Assert-True ([decimal]$cart.subtotal -eq [decimal]$variant.price) "Client price must be ignored"
    $cart = Invoke-RestMethod -Method Post -Uri "$base/api/v1/cart/add" -Headers @{"X-CART-ID"=$uuid} -ContentType "application/json" -Body $body
    Assert-True ($cart.items.Count -eq 1 -and $cart.items[0].quantity -eq 2) "Variant merge failed"
    $cart = Invoke-RestMethod "$base/api/v1/cart/$uuid"
    Assert-True ([decimal]$cart.subtotal -eq (2 * [decimal]$variant.price)) "Subtotal mismatch"
    Assert-True ($cart.currency -eq "DZD") "Unexpected currency"
    Write-Host "PASS: public catalogue, guest cart, authoritative price, variant merge and subtotal"
} finally {
    if ($uuid) { Invoke-RestMethod -Method Delete -Uri "$base/api/v1/cart/$uuid/clear" | Out-Null }
}

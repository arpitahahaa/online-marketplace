$ErrorActionPreference = 'Stop'

$projectRoot = $PSScriptRoot
$pidPath = Join-Path $projectRoot '.marketplace.pid'

function Get-MarketplaceListenerIds {
    $listenerIds = @(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique)
    if ($listenerIds.Count -gt 0) {
        return $listenerIds
    }

    # Get-NetTCPConnection can return no rows for a listener owned by another
    # elevation context. Fall back to netstat so only the verified app process
    # bound to port 8080 can be considered for shutdown.
    $netstatListenerIds = @(netstat.exe -ano -p tcp 2>$null | ForEach-Object {
        if ($_ -match '^\s*TCP\s+\S+:8080\s+\S+\s+LISTENING\s+(\d+)\s*$') {
            $Matches[1]
        }
    } | Select-Object -Unique)
    return $netstatListenerIds
}

function Test-MarketplacePage {
    try {
        $page = Invoke-WebRequest -Uri 'http://localhost:8080/' -UseBasicParsing -TimeoutSec 3
        return $page.Content.Contains('Marketly') -and $page.Content.Contains('Java JDBC marketplace demo')
    } catch {
        return $false
    }
}

try {
    $processIdsToStop = @()
    $listenerIds = Get-MarketplaceListenerIds

    if (Test-Path -LiteralPath $pidPath) {
        $processId = 0
        $pidText = (Get-Content -LiteralPath $pidPath -Raw).Trim()
        if ([int]::TryParse($pidText, [ref]$processId)) {
            $tracked = Get-Process -Id $processId -ErrorAction SilentlyContinue
            if ($tracked -and $tracked.ProcessName -in @('java', 'javaw') -and
                $processId -in $listenerIds -and (Test-MarketplacePage)) {
                $processIdsToStop += $processId
            }
        }
    }

    if ($processIdsToStop.Count -eq 0 -and (Test-MarketplacePage)) {
        $processIdsToStop = @($listenerIds | Where-Object {
            $listener = Get-Process -Id $_ -ErrorAction SilentlyContinue
            $listener -and $listener.ProcessName -in @('java', 'javaw')
        })
    }

    if ($processIdsToStop.Count -eq 0) {
        Remove-Item -LiteralPath $pidPath -Force -ErrorAction SilentlyContinue
        Write-Host 'Marketly is not running.'
        exit 0
    }

    foreach ($processId in $processIdsToStop) {
        Stop-Process -Id $processId -Force
    }
    Remove-Item -LiteralPath $pidPath -Force -ErrorAction SilentlyContinue
    Write-Host 'Marketly has been stopped.'
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
}

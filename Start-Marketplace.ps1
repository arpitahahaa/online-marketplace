$ErrorActionPreference = 'Stop'

$projectRoot = $PSScriptRoot
$jarPath = Join-Path $projectRoot 'target\marketplace-1.0.0.jar'
$pidPath = Join-Path $projectRoot '.marketplace.pid'
$logDirectory = Join-Path $projectRoot 'logs'
$stdoutPath = Join-Path $logDirectory 'marketplace.out.log'
$stderrPath = Join-Path $logDirectory 'marketplace.err.log'

function Get-MarketplaceListenerIds {
    $listenerIds = @(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique)
    if ($listenerIds.Count -gt 0) {
        return $listenerIds
    }

    # Get-NetTCPConnection can return no rows for a listener owned by another
    # elevation context. Fall back to netstat so the launcher can still verify
    # the exact process that owns port 8080.
    $netstatListenerIds = @(netstat.exe -ano -p tcp 2>$null | ForEach-Object {
        if ($_ -match '^\s*TCP\s+\S+:8080\s+\S+\s+LISTENING\s+(\d+)\s*$') {
            $Matches[1]
        }
    } | Select-Object -Unique)
    return $netstatListenerIds
}

function Test-MarketplaceServer {
    param([int]$ProcessId)

    $serverProcess = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
    if (-not $serverProcess -or $serverProcess.ProcessName -notin @('java', 'javaw')) {
        return $false
    }
    if ($ProcessId -notin (Get-MarketplaceListenerIds)) {
        return $false
    }

    try {
        $page = Invoke-WebRequest -Uri 'http://localhost:8080/' -UseBasicParsing -TimeoutSec 3
        return $page.Content.Contains('Marketly') -and $page.Content.Contains('Java JDBC marketplace demo')
    } catch {
        return $false
    }
}

function Test-MarketplacePort {
    $client = [System.Net.Sockets.TcpClient]::new()
    try {
        $connectTask = $client.ConnectAsync('127.0.0.1', 8080)
        if ($connectTask.Wait(300)) {
            $connectTask.GetAwaiter().GetResult()
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

try {
    Push-Location $projectRoot
    try {
        if (Test-Path -LiteralPath $pidPath) {
            $recordedId = 0
            $pidText = (Get-Content -LiteralPath $pidPath -Raw).Trim()
            if ([int]::TryParse($pidText, [ref]$recordedId) -and (Test-MarketplaceServer -ProcessId $recordedId)) {
                Write-Host 'Marketly is already running at http://localhost:8080'
                Start-Process 'http://localhost:8080'
                exit 0
            }
            Remove-Item -LiteralPath $pidPath -Force
        }

        $otherMarketplace = Get-MarketplaceListenerIds |
            Where-Object { Test-MarketplaceServer -ProcessId $_ } |
            Select-Object -First 1
        if ($otherMarketplace) {
            Set-Content -LiteralPath $pidPath -Value $otherMarketplace -Encoding ASCII
            Write-Host 'Marketly is already running at http://localhost:8080'
            Start-Process 'http://localhost:8080'
            exit 0
        }

        if (Test-MarketplacePort) {
            throw 'Port 8080 is already in use. Stop the other application on that port, then run Start Marketplace.bat again.'
        }

        $mavenLocal = Join-Path $projectRoot '.tools\apache-maven-3.9.16\bin\mvn.cmd'
        if (Test-Path -LiteralPath $mavenLocal) {
            Write-Host 'Building the marketplace...'
            & $mavenLocal '-Dmaven.repo.local=.m2repo' -q -DskipTests package
        } elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
            Write-Host 'Building the marketplace...'
            mvn '-Dmaven.repo.local=.m2repo' -q -DskipTests package
        } else {
            throw 'Maven is required. Install Maven 3.9+ or place it in .tools\apache-maven-3.9.16.'
        }
        if ($LASTEXITCODE -ne 0) {
            throw 'The build failed. Review the Maven output above and try again.'
        }
        if (-not (Test-Path -LiteralPath $jarPath)) {
            throw 'The build finished, but target\marketplace-1.0.0.jar was not created.'
        }

        $javaCommand = Get-Command java -ErrorAction Stop
        New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
        $arguments = '-jar "{0}"' -f $jarPath
        $server = Start-Process -FilePath $javaCommand.Source -ArgumentList $arguments -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath
        Set-Content -LiteralPath $pidPath -Value $server.Id -Encoding ASCII

        $ready = $false
        $deadline = (Get-Date).AddSeconds(25)
        while ((Get-Date) -lt $deadline) {
            $server.Refresh()
            if ($server.HasExited) {
                Remove-Item -LiteralPath $pidPath -Force -ErrorAction SilentlyContinue
                if (Test-Path -LiteralPath $stderrPath) {
                    Get-Content -LiteralPath $stderrPath -Tail 20
                }
                throw 'Marketly stopped while starting. Check logs\marketplace.err.log for details.'
            }
            if (Test-MarketplacePort) {
                $ready = $true
                break
            }
            Start-Sleep -Milliseconds 500
        }

        if (-not $ready) {
            throw 'Marketly did not respond on port 8080 within 25 seconds. Check logs\marketplace.err.log.'
        }

        Write-Host 'Marketly is running at http://localhost:8080'
        Write-Host 'Use Stop Marketplace.bat when you are finished.'
        Start-Process 'http://localhost:8080'
    } finally {
        Pop-Location
    }
} catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    exit 1
}

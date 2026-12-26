#Requires -Version 5.1
[CmdletBinding()]
param([switch]$SomenteBackend)

$ErrorActionPreference = 'Stop'
$jdk = "$env:USERPROFILE\.jdks\jdk-21"
if (-not (Test-Path "$jdk\bin\javac.exe")) {
    throw "JDK 21 nao encontrado em $jdk."
}

if (-not $SomenteBackend) {
    $teste = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Any, 3000)
    try {
        if ([Net.Sockets.Socket]::OSSupportsIPv6) {
            $teste = [Net.Sockets.TcpListener]::new([Net.IPAddress]::IPv6Any, 3000)
            $teste.Server.DualMode = $true
        }
        $teste.Server.ExclusiveAddressUse = $true
        $teste.Start()
    } catch {
        throw 'Porta 3000 em uso ou indisponivel. Libere a porta ou execute .\iniciar.ps1 -SomenteBackend.'
    } finally {
        $teste.Stop()
    }
    Get-Command npm.cmd -ErrorAction Stop | Out-Null
}

function Test-HubDockerEngine {
    $ErrorActionPreference = 'Continue'
    $resultado = docker info --format '{{.ServerVersion}}' 2>&1
    if ($LASTEXITCODE -ne 0 -and "$resultado" -match 'permission denied|access is denied|acesso negado') {
        throw "Sem acesso ao motor Docker nesta sessao. $resultado"
    }
    return $LASTEXITCODE -eq 0
}

Push-Location (Join-Path $PSScriptRoot 'english-teacher-hub-backend')
try {
    docker compose config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Confira o .env do backend e o Docker Compose.' }

    # O cliente pode estar instalado mesmo com o motor parado.
    if (-not (Test-HubDockerEngine)) {
        docker desktop start --timeout 120
        if ($LASTEXITCODE -ne 0 -or -not (Test-HubDockerEngine)) {
            throw 'Falha ao iniciar o Docker Desktop. Verifique a instalacao e as permissoes.'
        }
    }

    $javaAnterior = $env:JAVA_HOME
    $pathAnterior = $env:Path
    try {
        $env:JAVA_HOME = $jdk
        $env:Path = "$jdk\bin;$pathAnterior"
        .\mvnw.cmd package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar a API.' }
    } finally {
        $env:JAVA_HOME = $javaAnterior
        $env:Path = $pathAnterior
    }
    docker compose up -d --build --wait
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao subir os servicos. Verifique docker compose logs no backend.' }
    docker compose ps
} finally {
    Pop-Location
}

if ($SomenteBackend) { return }

Push-Location (Join-Path $PSScriptRoot 'english-teacher-hub-frontend')
try {
    if (-not (Test-Path -LiteralPath node_modules -PathType Container)) {
        npm.cmd ci
        if ($LASTEXITCODE -ne 0) { throw 'Falha na instalacao das dependencias do frontend.' }
    }
    Write-Host 'Banco e API saudaveis. Iniciando a interface em http://localhost:3000'
    npm.cmd run dev -- --port 3000
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao iniciar o Next.js na porta 3000.' }
} finally {
    Pop-Location
}

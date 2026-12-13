$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$javac = Get-Command javac -ErrorAction SilentlyContinue
$java = Get-Command java -ErrorAction SilentlyContinue
if (-not $javac -or -not $java) {
    throw 'Java JDK 17 or newer is required. Install it, then run this file again.'
}

$secureKey = Read-Host 'Enter your Groq API key (input is hidden)' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureKey)
try {
    $apiKey = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    if ([string]::IsNullOrWhiteSpace($apiKey)) {
        throw 'A Groq API key is required to start the Groq-enabled server.'
    }

    $sources = Get-ChildItem 'src\main\java\tableturn\*.java' | ForEach-Object { $_.FullName }
    & $javac.Source -encoding UTF-8 -d out $sources
    if ($LASTEXITCODE -ne 0) {
        throw 'TableTurn compilation failed.'
    }

    $env:GROQ_API_KEY = $apiKey
    & $java.Source -cp out tableturn.Main 8080
    if ($LASTEXITCODE -ne 0) {
        throw 'TableTurn server stopped with an error.'
    }
} finally {
    Remove-Item Env:\GROQ_API_KEY -ErrorAction SilentlyContinue
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
}

<#
.SYNOPSIS
Generates the project Markdown documentation as PDF files.

.DESCRIPTION
Converts every Markdown file under docs/ and writes the PDFs under
target/documentation/, preserving the source directory structure. The logos and
external-documents directories are excluded. Existing generated documentation
is removed by default so deleted source documents do not leave stale PDFs.

.PARAMETER KeepExisting
Keeps existing files in target/documentation instead of cleaning the output
directory before generation.

.PARAMETER JavaPath
Uses a specific Java executable. By default, the script prefers JAVA_HOME and
then searches PATH.

.EXAMPLE
./bin/generate-documentation.ps1

.EXAMPLE
./bin/generate-documentation.ps1 -KeepExisting
#>

[CmdletBinding()]
param(
    [switch]$KeepExisting,
    [string]$JavaPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repositoryRoot = [System.IO.Path]::GetFullPath(
    (Join-Path $PSScriptRoot '..')
)
$documentationRoot = Join-Path $repositoryRoot 'docs'
$outputRoot = Join-Path $repositoryRoot 'target\documentation'
$converterPath = Join-Path $repositoryRoot 'tools\markdown-2-pdf.jar'
$coverLogoPath = Join-Path $repositoryRoot 'docs\logos\logo-playtournament.png'
$headerLogoPath = Join-Path $repositoryRoot 'docs\logos\logo-playtournament.png'
$footerLogoPath = Join-Path $repositoryRoot 'docs\logos\logo-brainplaysolutions-image.png'

$requiredPaths = @(
    $documentationRoot,
    $converterPath,
    $coverLogoPath,
    $footerLogoPath
)

foreach ($requiredPath in $requiredPaths) {
    if (-not (Test-Path -LiteralPath $requiredPath)) {
        throw "Required path does not exist: $requiredPath"
    }
}

$expectedOutputRoot = [System.IO.Path]::GetFullPath(
    (Join-Path $repositoryRoot 'target\documentation')
)
if ([System.IO.Path]::GetFullPath($outputRoot) -ne $expectedOutputRoot) {
    throw "Refusing to generate outside the expected output directory: $expectedOutputRoot"
}

if ([string]::IsNullOrWhiteSpace($JavaPath)) {
    $javaHomeExecutable = $null
    $javaExecutableName = if ($env:OS -eq 'Windows_NT') {
        'java.exe'
    }
    else {
        'java'
    }

    if (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
        $javaHomeExecutable = Join-Path $env:JAVA_HOME "bin\$javaExecutableName"
    }

    if ($javaHomeExecutable -and (Test-Path -LiteralPath $javaHomeExecutable)) {
        $JavaPath = $javaHomeExecutable
    }
    else {
        $javaCommand = Get-Command 'java' -CommandType Application -ErrorAction SilentlyContinue
        if ($null -eq $javaCommand) {
            throw 'Java 17 or later is required. Set JAVA_HOME or pass -JavaPath.'
        }

        $JavaPath = $javaCommand.Source
    }
}

if (-not (Test-Path -LiteralPath $JavaPath -PathType Leaf)) {
    throw "Java executable does not exist: $JavaPath"
}

$excludedDirectories = @('logos', 'external-documents')
$documentationRootPrefix = $documentationRoot.TrimEnd(
    [System.IO.Path]::DirectorySeparatorChar,
    [System.IO.Path]::AltDirectorySeparatorChar
) + [System.IO.Path]::DirectorySeparatorChar

$markdownFiles = @(
    Get-ChildItem -LiteralPath $documentationRoot -Recurse -File -Filter '*.md' |
        Where-Object {
            $relativePath = $_.FullName.Substring($documentationRootPrefix.Length)
            $pathSegments = $relativePath -split '[\\/]'
            -not ($excludedDirectories | Where-Object { $_ -in $pathSegments })
        }
)

if ($markdownFiles.Count -eq 0) {
    throw "No Markdown documents were found under $documentationRoot"
}

$javaArguments = @(
    '-jar',
    $converterPath,
    $documentationRoot,
    $outputRoot,
    '--cover-logo',
    $coverLogoPath,
    '--header-logo',
    $headerLogoPath,
    '--footer-logo',
    $footerLogoPath,
    '--exclude',
    'logos',
    '--exclude',
    'external-documents'
)

if (-not $KeepExisting) {
    $javaArguments += '--clean'
}

Push-Location $repositoryRoot
try {
    & $JavaPath @javaArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Documentation conversion failed with exit code $LASTEXITCODE."
    }
}
finally {
    Pop-Location
}

$generatedPdfFiles = @(
    Get-ChildItem -LiteralPath $outputRoot -Recurse -File -Filter '*.pdf'
)

if ($generatedPdfFiles.Count -lt $markdownFiles.Count) {
    throw (
        'Documentation conversion generated fewer PDF files than expected: ' +
        "$($generatedPdfFiles.Count) generated for $($markdownFiles.Count) Markdown files."
    )
}

Write-Host (
    "Generated $($generatedPdfFiles.Count) PDF file(s) in $outputRoot " +
    "from $($markdownFiles.Count) Markdown document(s)."
)

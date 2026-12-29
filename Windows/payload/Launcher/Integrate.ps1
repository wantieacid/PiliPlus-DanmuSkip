# Windows PowerShell 5.1+; public opt-in launcher for one known, validated build.
[CmdletBinding()]
param([ValidateSet('Install','Restore','Status')][string]$Action='Status')
$ErrorActionPreference='Stop'
$dir=Split-Path -Parent $PSScriptRoot
$base=Split-Path -Parent $dir
$entry=Join-Path $base 'piliplus.exe'
$original=Join-Path $base 'PiliPlus.Original.exe'
$helper=Join-Path $dir 'PiliSkip.exe'
$settings=Join-Path $dir 'Settings.ps1'
$launcher=Join-Path $PSScriptRoot 'PiliSkipLauncher.exe'
$marker=Join-Path $dir 'native-launcher.flag'
$flag=Join-Path $dir 'configured.flag'
$version='PiliSkip-public-Windows-2.2.2+5726-v1'
$clientSHA='53B43EF086190134328DDD3DC3AEE1FB72109F8469E5C771F55A42A10BA3FB24'
$helperSHA='C9A209E079DD0023F3DBA26ED7F13597B837C088574AD0D0FD56898669B41B93'
$scriptSHA='F392A1F7797AD3E67C25B4D55B615FFEA65624D4FB80B9D848A4B7B46DE94408'
$launcherSHA='1144876A6B0F5DF2FF38010A7F617F3310B9C0A4E8E7608795A5237EC8753272'
function Get-FileDigest([string]$File) {
    if(-not [IO.File]::Exists($File)){return 'absent'}
    if(([IO.File]::GetAttributes($File) -band [IO.FileAttributes]::ReparsePoint) -ne 0){throw "Refusing linked file: $File"}
    $algorithm=[Security.Cryptography.SHA256]::Create()
    $stream=[IO.File]::OpenRead($File)
    try{return ([BitConverter]::ToString($algorithm.ComputeHash($stream))).Replace('-','')}
    finally{$stream.Dispose();$algorithm.Dispose()}
}
function Assert-Digest([string]$File,[string]$Hash) {
    if((Get-FileDigest $File) -ne $Hash){throw "Unsupported or changed file: $File"}
}
function Assert-Closed {
    foreach($proc in (Get-Process -Name 'piliplus','PiliPlus.Original','PiliSkip' -ErrorAction SilentlyContinue)){
        if($proc.Path -in @($entry,$original,$helper)){throw 'Completely exit PiliPlus and the helper first.'}
    }
}
function Assert-Marker {
    if((Get-FileDigest $marker) -eq 'absent' -or [IO.File]::ReadAllText($marker) -cne $version){throw 'Marker missing or from a different installer.'}
}
foreach($path in @($base,$dir,$PSScriptRoot)){
    if(-not [IO.Directory]::Exists($path) -or ([IO.File]::GetAttributes($path) -band [IO.FileAttributes]::ReparsePoint) -ne 0){throw "Invalid directory: $path"}
}
if((Split-Path -Leaf $dir) -ine 'PiliSkip'){throw 'Use the original PiliSkip folder layout.'}
if($Action -eq 'Status'){
    foreach($file in @($entry,$original,$helper,$settings,$launcher,$marker)){Write-Output ((Split-Path -Leaf $file)+' '+(Get-FileDigest $file))}
    return
}
$guard=New-Object System.Threading.Mutex($false,'Local\PiliSkip.Setup.38765')
$acquired=$false
try{
    try{$acquired=$guard.WaitOne(20000)}catch [Threading.AbandonedMutexException]{$acquired=$true}
    if(-not $acquired){throw 'Another setup is running.'}
    Assert-Closed
    Assert-Digest $settings $scriptSHA
    Assert-Digest $helper $helperSHA
    Assert-Digest $launcher $launcherSHA
    if(Test-Path -LiteralPath (Join-Path $dir 'BeforeLauncher')){throw 'Private or older integration detected. Use its own restore procedure.'}
    $temp=Join-Path $dir ('launcher.'+[Guid]::NewGuid().ToString('N')+'.tmp')
    if($Action -eq 'Install'){
        Assert-Digest $entry $clientSHA
        if((Test-Path -LiteralPath $marker) -or (Test-Path -LiteralPath $original)){throw 'An installation or backup already exists. No overwrite.'}
        if((Get-FileDigest $flag) -eq 'absent' -or [IO.File]::ReadAllText($flag).Trim() -ne '1'){throw 'Run PiliSkip.exe once, then exit.'}
        $report=& $settings -Action Status
        if($report -notmatch '(?m)^Configured=True\r?$'){throw 'Default helper settings are required. Run the enable script and exit first.'}
        [IO.File]::Copy($launcher,$temp,$false)
        $marked=$false
        try{
            Assert-Digest $temp $launcherSHA
            $stream=[IO.File]::Open($marker,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
            $marked=$true
            try{
                $bytes=[Text.Encoding]::ASCII.GetBytes($version)
                $stream.Write($bytes,0,$bytes.Length)
                $stream.Flush($true)
            }finally{$stream.Dispose()}
            Assert-Marker
            Assert-Closed
            Assert-Digest $entry $clientSHA
            # File.Move refuses to overwrite a pre-existing backup or a new entry.
            [IO.File]::Move($entry,$original)
            try{
                Assert-Digest $original $clientSHA
                [IO.File]::Move($temp,$entry)
            }catch{
                [IO.File]::Move($original,$entry)
                throw
            }
        }catch{
            if($marked -and -not [IO.File]::Exists($original)){Assert-Marker;[IO.File]::Delete($marker)}
            throw
        }finally{
            if([IO.File]::Exists($temp)){Assert-Digest $temp $launcherSHA;[IO.File]::Delete($temp)}
        }
        Assert-Digest $entry $launcherSHA
        Assert-Digest $original $clientSHA
    }else{
        Assert-Marker
        Assert-Digest $original $clientSHA
        Assert-Digest $entry $launcherSHA
        Assert-Closed
        [IO.File]::Move($entry,$temp)
        try{
            Assert-Digest $temp $launcherSHA
            Assert-Digest $original $clientSHA
            [IO.File]::Move($original,$entry)
        }catch{
            [IO.File]::Move($temp,$entry)
            throw
        }
        Assert-Digest $entry $clientSHA
        Assert-Marker
        [IO.File]::Delete($marker)
        Assert-Digest $temp $launcherSHA
        [IO.File]::Delete($temp)
    }
    Write-Output ("Verified "+$Action+". Original SHA256="+$clientSHA)
}finally{
    if($acquired){$guard.ReleaseMutex()}
    $guard.Dispose()
}

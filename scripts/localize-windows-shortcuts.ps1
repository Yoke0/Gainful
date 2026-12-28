param(
    [Parameter(Mandatory = $true)]
    [string]$MsiPath
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $MsiPath)) {
    throw "MSI not found: $MsiPath"
}

$installer = New-Object -ComObject WindowsInstaller.Installer
$database = $installer.OpenDatabase($MsiPath, 1)

function Invoke-MsiQuery {
    param([Parameter(Mandatory = $true)][string]$Sql)
    $view = $database.OpenView($Sql)
    try {
        $view.Execute() | Out-Null
    } finally {
        $view.Close() | Out-Null
    }
}

function Test-MsiQuery {
    param([Parameter(Mandatory = $true)][string]$Sql)
    $view = $database.OpenView($Sql)
    try {
        $view.Execute() | Out-Null
        $hasRow = $null -ne $view.Fetch()
    } finally {
        $view.Close() | Out-Null
    }
    return [bool]$hasRow
}

$marker = 'GAINFUL_SHORTCUT_LOCALIZATION'

# VBScript custom actions are limited to 255 characters in the CustomAction table.
# The Gainful shortcut and menu-group names mirror packageName/menuGroup in
# build-logic/convention/src/main/kotlin/com/yoke/gainful/desktop/DesktopDistribution.kt.
$actions = @(
    @{
        Name = 'GainfulSetPaths'
        Script = 'On Error Resume Next: Session.Property("D") = Session.Property("DesktopFolder"): Session.Property("M") = Session.Property("ProgramMenuFolder") & "\Gainful": Session.Property("P") = Session.Property("ProgramMenuFolder")'
        Sequence = 1050
        Condition = '1'
    },
    @{
        Name = 'GainfulSetLocalizedName'
        Script = 'On Error Resume Next: If InStr("2052,1028,3076,4100,5124", Session.Property("SystemLanguageID")) > 0 Then Session.Property("L") = ChrW(&H76C8) & ChrW(&H8FF9)'
        Sequence = 1051
        Condition = 'NOT REMOVE'
    },
    @{
        Name = 'GainfulLocalizeDesktopShortcut'
        Script = 'On Error Resume Next: n=Session.Property("L"): If n <> "" Then Set f=CreateObject("Scripting.FileSystemObject"): d=Session.Property("D"): If f.FileExists(d & "\Gainful.lnk") Then f.MoveFile d & "\Gainful.lnk", d & "\" & n & ".lnk"'
        Sequence = 4550
        Condition = 'NOT REMOVE'
    },
    @{
        Name = 'GainfulLocalizeStartMenuShortcut'
        Script = 'On Error Resume Next: n=Session.Property("L"): If n <> "" Then Set f=CreateObject("Scripting.FileSystemObject"): m=Session.Property("M"): If f.FileExists(m & "\Gainful.lnk") Then f.MoveFile m & "\Gainful.lnk", m & "\" & n & ".lnk"'
        Sequence = 4551
        Condition = 'NOT REMOVE'
    },
    @{
        Name = 'GainfulLocalizeStartMenuFolder'
        Script = 'On Error Resume Next: n=Session.Property("L"): If n <> "" Then Set f=CreateObject("Scripting.FileSystemObject"): m=Session.Property("M"): If f.FolderExists(m) Then f.MoveFolder m, Session.Property("P") & "\" & n'
        Sequence = 4552
        Condition = 'NOT REMOVE'
    },
    @{
        Name = 'GainfulRemoveLocalizedDesktopShortcut'
        Script = 'On Error Resume Next: Set f=CreateObject("Scripting.FileSystemObject"): d=Session.Property("D"): n=ChrW(&H76C8) & ChrW(&H8FF9): If f.FileExists(d & "\" & n & ".lnk") And Not f.FileExists(d & "\Gainful.lnk") Then f.DeleteFile d & "\" & n & ".lnk", True'
        Sequence = 3250
        Condition = 'REMOVE'
    },
    @{
        Name = 'GainfulRemoveLocalizedStartMenuFolder'
        Script = 'On Error Resume Next: Set f=CreateObject("Scripting.FileSystemObject"): p=Session.Property("P"): n=ChrW(&H76C8) & ChrW(&H8FF9): If f.FolderExists(p & "\" & n) And Not f.FolderExists(p & "\Gainful") Then f.DeleteFolder p & "\" & n, True'
        Sequence = 3251
        Condition = 'REMOVE'
    }
)

try {
    if (Test-MsiQuery "SELECT ``Property`` FROM ``Property`` WHERE ``Property`` = '$marker'") {
        Write-Host 'Windows shortcuts are already localized.'
        return
    }

    foreach ($action in $actions) {
        $name = $action.Name
        $script = $action.Script.Replace("'", "''")
        if (-not (Test-MsiQuery "SELECT ``Action`` FROM ``CustomAction`` WHERE ``Action`` = '$name'")) {
            Invoke-MsiQuery "INSERT INTO ``CustomAction`` (``Action``, ``Type``, ``Source``, ``Target``) VALUES ('$name', 38, NULL, '$script')"
        }
        if (-not (Test-MsiQuery "SELECT ``Action`` FROM ``InstallExecuteSequence`` WHERE ``Action`` = '$name'")) {
            Invoke-MsiQuery "INSERT INTO ``InstallExecuteSequence`` (``Action``, ``Condition``, ``Sequence``) VALUES ('$name', '$($action.Condition)', $($action.Sequence))"
        }
    }

    Invoke-MsiQuery "INSERT INTO ``Property`` (``Property``, ``Value``) VALUES ('$marker', '1')"
    $database.Commit()
    Write-Host 'Windows shortcuts localized for Chinese systems.'
}
finally {
    if ($null -ne $database) {
        [System.Runtime.InteropServices.Marshal]::ReleaseComObject($database) | Out-Null
    }
    if ($null -ne $installer) {
        [System.Runtime.InteropServices.Marshal]::ReleaseComObject($installer) | Out-Null
    }
}

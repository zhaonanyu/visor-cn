param([string]$Jdk=$env:JAVA_HOME,[string]$Platform="$env:ANDROID_HOME\platforms\android-37.0",[string]$Tools="$env:ANDROID_HOME\build-tools\37.0.0",[string]$Keys="..\signing")
$ErrorActionPreference="Stop"
$env:JAVA_HOME=(Resolve-Path $Jdk).Path
$env:Path="$env:JAVA_HOME\bin;$Tools;$env:Path"
$jar="$Platform\android.jar"
function Invoke-Checked([string]$exe,[string[]]$params) {
 & $exe @params
 if ($LASTEXITCODE -ne 0) {throw "$exe failed ($LASTEXITCODE)"}
}
if (!(Test-Path $Keys)){New-Item -Type Directory -Path $Keys | Out-Null}
$Keys=(Resolve-Path $Keys).Path
$pwdFile=Join-Path $Keys 'password'
$key=Join-Path $Keys 'visor-cn.p12'
if (!(Test-Path $key)){
 [IO.File]::WriteAllText([IO.Path]::GetFullPath($pwdFile),[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)))
 Invoke-Checked keytool.exe @('-genkeypair','-alias','visorcn','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Visor CN Local','-storetype','PKCS12','-keystore',$key,'-storepass:file',$pwdFile)
}
$dir="build"
New-Item -Type Directory -Force "$dir/gen","$dir/bin","$dir/dex","$dir/test" | Out-Null
Invoke-Checked javac.exe @('-encoding','UTF-8','-d',"$dir/test",'src/Rules.java','test/Checks.java')
Invoke-Checked java.exe @('-ea','-cp',"$dir/test",'cn.local.visorlink.Checks')
Invoke-Checked aapt2.exe @('compile','--dir','res','-o',"$dir/res.zip")
Invoke-Checked aapt2.exe @('link','-o',"$dir/base.apk",'-I',$jar,'--manifest','AndroidManifest.xml','--java',"$dir/gen","$dir/res.zip")
Get-ChildItem aidl -Recurse -Filter *.aidl | ForEach-Object {
 Invoke-Checked aidl.exe @('--lang=java',"-p$Platform\framework.aidl","-I$pwd\aidl","-o$dir/gen",$_.FullName)
}
$sources=(Get-ChildItem src,"$dir/gen" -Recurse -Filter *.java).FullName
Invoke-Checked javac.exe (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-bootclasspath',"$jar;$Tools\core-lambda-stubs.jar",'-d',"$dir/bin")+$sources)
Invoke-Checked jar.exe @('cf',"$dir/classes.jar",'-C',"$dir/bin",'.')
Invoke-Checked java.exe @('-cp',"$Tools/lib/d8.jar",'com.android.tools.r8.D8','--release','--min-api','33','--lib',$jar,'--output',"$dir/dex","$dir/classes.jar")
Invoke-Checked jar.exe @('uf',"$dir/base.apk",'-C',"$dir/dex",'classes.dex')
Invoke-Checked zipalign.exe @('-f','4',"$dir/base.apk","$dir/aligned.apk")
Invoke-Checked java.exe @('-jar',"$Tools/lib/apksigner.jar",'sign','--ks',$key,'--ks-pass',"file:$pwdFile",'--out',"$dir/VisorCN.apk","$dir/aligned.apk")
Invoke-Checked java.exe @('-jar',"$Tools/lib/apksigner.jar",'verify','--verbose',"$dir/VisorCN.apk")

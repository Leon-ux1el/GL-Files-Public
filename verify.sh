#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/verification
classpath=""
for dependency in libs/*.jar; do classpath="${classpath:+$classpath:}$dependency"; done
java com.sun.tools.javac.Main -encoding UTF-8 -cp "$classpath" -d build/verification app/src/main/java/com/gl/files/{AudioTime,TextDocument,MenuIcons,FileOps,TransferIO,NavigationHistory,TextCodec,ArchiveEngine,ArchiveTree,ArchiveFormat,RemoteClient,LanHttpServer,AppBackup,RestrictedPaths,ProtectedWriteOps,TrashOps,StorageUsage,OfficeXml,WordHtml,OfficeChart,BookHtml,StorageAnalysis}.java tests/{AudioTimeTest,TextDocumentTest,MenuIconsTest,FileOpsTest,AdvancedTest,RarTest,RemoteTest,AppBackupTest,RestrictedPathsTest,ProtectedWriteOpsTest,TrashOpsTest,StorageUsageTest,ArchivePasswordTest,OfficePreviewTest,NetworkAccessTest,SftpTest,NavigationHistoryTest,ArchiveBrowserTest,ArchiveFormatTest,LargeArchiveTest,Zip64Check}.java
for test in AudioTimeTest TextDocumentTest MenuIconsTest FileOpsTest AdvancedTest RarTest AppBackupTest RestrictedPathsTest ProtectedWriteOpsTest TrashOpsTest StorageUsageTest ArchivePasswordTest OfficePreviewTest NetworkAccessTest NavigationHistoryTest ArchiveBrowserTest ArchiveFormatTest; do java -cp "build/verification:$classpath" "com.gl.files.$test"; done
if [ "${GL_NETWORK_TESTS:-0}" = "1" ]; then
 python3 - <<'PY'
import subprocess,pathlib,sys
classpath='build/verification:'+':'.join(str(p) for p in pathlib.Path('libs').glob('*.jar'))
server=subprocess.Popen([sys.executable,'scripts/network_fixtures.py'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=open('build/network-fixture.log','w'),text=True)
try:
 ready=server.stdout.readline().strip();print(ready,flush=True)
 if not ready.startswith('READY'):raise RuntimeError('Test fixture failed; install pyftpdlib and impacket into .testdeps')
 subprocess.run(['java','-cp',classpath,'com.gl.files.RemoteTest'],check=True,timeout=100)
finally:
 try:server.communicate('stop\n',timeout=10)
 except subprocess.TimeoutExpired:server.kill()
PY
fi
if [ "${GL_SFTP_TESTS:-0}" = "1" ]; then
 python3 scripts/sftp_fixture.py
fi

if [ "${GL_LARGE_ARCHIVE_TESTS:-0}" = "1" ]; then java -Xmx256m -cp "build/verification:$classpath" com.gl.files.LargeArchiveTest; python3 scripts/test_zip64.py; fi

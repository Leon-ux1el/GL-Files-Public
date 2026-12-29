from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_STORED
import tempfile, subprocess
with tempfile.TemporaryDirectory(prefix='gl-zip64-') as folder:
    archive=Path(folder)/'zip64.zip'
    size=4*1024**3+1024
    with ZipFile(archive,'w',allowZip64=True) as z:
        info=ZipInfo('huge.bin'); info.compress_type=ZIP_STORED
        with z.open(info,'w',force_zip64=True) as out:
            z.fp.seek(size,1); out._file_size=size
        z.writestr('folder/tiny.txt',b'large archive opens')
    subprocess.run(['java','-Xmx256m','-cp','build/verification:libs/*','com.gl.files.Zip64Check',str(archive),str(Path(folder)/'out')],check=True)

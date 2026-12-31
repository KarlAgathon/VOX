"""Use the first human speech recording from each pinned FLEURS test split."""
import subprocess
import tarfile
import shutil
import pathlib

base = "https://huggingface.co/datasets/google/fleurs/resolve/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data"
for locale, sample in [('en_us','1003119935936341070'),('bs_ba','10005377857209247030'),('de_de','10004059102127011984')]:
    lang = locale[:2]
    url = f"{base}/{locale}/audio/test.tar.gz"
    with subprocess.Popen(['curl','-fsSL','--retry','3','--range','0-2999999',url], stdout=subprocess.PIPE) as stream:
        with tarfile.open(fileobj=stream.stdout,mode='r|gz') as archive:
            for entry in archive:
                if entry.isfile() and pathlib.Path(entry.name).name == sample+'.wav':
                    with open(lang+'.wav','wb') as out:
                        shutil.copyfileobj(archive.extractfile(entry),out)
                    break
            else:
                raise RuntimeError('Missing FLEURS sample '+sample)
        stream.stdout.close()
    subprocess.run(['ffmpeg','-loglevel','error','-y','-i',lang+'.wav','-ar','16000','-ac','1','-f','f32le',lang+'.raw'],check=True)

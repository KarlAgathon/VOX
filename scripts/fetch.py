"""Fetch only pinned upstream Rust sources and the five required runtime files."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import hashlib, subprocess

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets'
def fetch(job):
    url, path, digest, git = job
    path.parent.mkdir(parents=True, exist_ok=True)
    def checksum(file):
        b = file.read_bytes()
        if git:
            return hashlib.sha1(f'blob {len(b)}\0'.encode()+b).hexdigest()
        return hashlib.sha256(b).hexdigest()
    if path.exists() and checksum(path) == digest:
        return
    temp = path.with_suffix('.part')
    subprocess.run(['curl','-fsSL','--retry','3',url,'-o',temp],check=True)
    if checksum(temp) != digest:
        raise ValueError(f'Checksum mismatch for {path}')
    temp.replace(path)
    print('Verified',path.name, flush=True)

jobs = []
for git, lock, url, dest in [
    (True,root/'scripts/source.lock','https://raw.githubusercontent.com/dkaraush/tinyasr/{}/',root/'build/tinyasr'),
    (False,assets/'models.lock','https://huggingface.co/TelegramMessenger/TinyASR/resolve/{}/models/',assets/'packs')
]:
    revision,*entries = lock.read_text().splitlines()
    for entry in entries:
        digest,*_,name = entry.split()
        jobs.append((url.format(revision)+name,dest/(name if git else name+'.pack'),digest,git))
with ThreadPoolExecutor(6) as pool:
    list(pool.map(fetch,jobs))

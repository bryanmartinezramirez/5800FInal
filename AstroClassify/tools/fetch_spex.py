"""Fetch public SpeX Prism standards. Raw files keep original citation headers."""
from pathlib import Path
from urllib.request import urlopen
from urllib.parse import quote
import tempfile

refs=Path(__file__).resolve().parents[1]/"references"
refs.mkdir(exist_ok=True)
base="https://cass.ucsd.edu/~ajb/browndwarfs/spexprism/spectra/"
sources=[
    ("L0","spex-prism_2MASPJ0345432+254023_20030905_BUR06B.txt","Burgasser & McElwain 2006, AJ 131, 1007"),
    ("T4","spex-prism_2MASSIJ2254188+312349_20030918_BUR04B.txt","Burgasser et al. 2004, AJ 127, 2856"),
]
index=refs/"index.tsv"
lines=index.read_text().splitlines() if index.exists() else []
for label,remote,citation in sources:
    with urlopen(base+quote(remote), timeout=50) as response:
        data=response.read()
    if b"F_lambda" not in data or not data.startswith(b"#"):
        raise ValueError("Unexpected spectrum from "+remote)
    filename="spex-"+label+".txt"
    temp=refs/(filename+".part")
    temp.write_bytes(data)
    temp.replace(refs/filename)
    item="\t".join(["SPLAT",label,filename,citation+" · SpeX Prism Library"])
    lines=[s for s in lines if not s.startswith("SPLAT\t"+label+"\t"+filename+"\t")]
    lines.append(item)
tmp=index.with_suffix(".tmp")
tmp.write_text("\n".join(lines)+"\n")
tmp.replace(index)
print("Installed the published L0 and T4 standards. Restart AstroClassify to load them.")

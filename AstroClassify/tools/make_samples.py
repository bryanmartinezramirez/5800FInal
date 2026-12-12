"""Regenerate the three classroom spectra. Uses only the Python standard library."""
from pathlib import Path
from math import exp
from random import Random
import struct

out = Path(__file__).resolve().parents[1] / "src/main/resources/static/samples"
out.mkdir(parents=True, exist_ok=True)
rng = Random(5800)
points = []
for i in range(271):
    x = (1050 + 5*i)/1000
    def p(center, width):
        return exp(-0.5*((x-center)/width)**2)
    y = .72+.52*p(1.27,.085)+.55*p(1.61,.12)+.24*p(2.10,.12)-.49*p(1.155,.038)-.46*p(1.5,.048)-.56*p(2.23,.052)-.48*p(1.39,.052)-.45*p(1.88,.085)+rng.gauss(0,.015)
    points.append((x,y,.035))
for filename, error in [("demo-T4.csv", None), ("low-snr.csv", 2)]:
    with (out/filename).open("w") as f:
        f.write("wave_um,flux,error,contaminated\n")
        for x,y,s in points:
            f.write(f"{x:.3f},{y:.7f},{error or s},0\n")

def header(cards):
    rows = []
    for key, value in cards:
        fmt = f"'{value}'".ljust(20) if isinstance(value,str) and value not in ['T','F'] else str(value).rjust(20)
        rows.append(f"{key:<8}= {fmt}".ljust(80))
    raw = (''.join(rows)+'END'.ljust(80)).encode('ascii')
    return raw.ljust((len(raw)+2879)//2880*2880,b' ')
primary = header([('SIMPLE','T'),('BITPIX',8),('NAXIS',0),('EXTEND','T')])
table = header([('XTENSION','BINTABLE'),('BITPIX',8),('NAXIS',2),('NAXIS1',24),('NAXIS2',len(points)),('PCOUNT',0),('GCOUNT',1),('TFIELDS',3),('TTYPE1','WAVELENGTH'),('TFORM1','1D'),('TUNIT1','Angstrom'),('TTYPE2','FLUX'),('TFORM2','1D'),('TTYPE3','FLUX_ERROR'),('TFORM3','1D'),('EXTNAME','EXTRACT1D')])
raw=b''.join(struct.pack('>ddd',x*10000,y,s) for x,y,s in points)
(out/'demo-T4.fits').write_bytes(primary+table+raw.ljust((len(raw)+2879)//2880*2880,b'\x00'))

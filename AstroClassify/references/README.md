# Reference spectra
The application includes three synthetic classroom references, two observed SpeX standards and two SAND FITS models. Add further empirical standards or model spectra here. With Docker this directory is already mounted at `/references`. With Maven set `ASTRO_REFERENCE_DIR` to this directory's absolute path.

Run `python3 tools/fetch_spex.py` from the AstroClassify root for two observed SpeX Prism standards. The script retains each spectrum's citation and updates the manifest without removing custom entries. Run `docker compose restart astro` afterward.

For your SPLAT exports or SAND atmosphere grid, write a two-column ASCII file per reference, with wavelength in micrometers and flux proportional to Fλ. Lines starting with `#` are comments. An optional third noise column is ignored for references. Use a single, increasing, unique wavelength grid with the required J/H/K windows. Convert units, remove invalid bins and resample high-resolution models to the observation’s line-spread function before importing. Up to 100,000 valid reference bins are supported.

In `index.tsv` add four tab-separated fields per line. The fields are family (`SPLAT` or `SAND`), display label, relative filename and citation/provenance. Example lines below describe files you supply.

```text
SPLAT	L0	spex-L0.txt	Burgasser & McElwain 2006, AJ 131, 1007
SAND	Teff 1200 K · log g 5.0	my-sand-1200K.txt	Gerasimov et al. SAND grid, exact model release and composition
```

The nearest SAND label identifies an atmosphere model. Temperature and surface gravity do not establish a spectral subtype. Ratio and template methods can use local references. The teaching forest uses its fixed synthetic label set.

[SpeX Prism Library](https://cass.ucsd.edu/~ajb/browndwarfs/spexprism/library.html) · [SPLAT](https://splat.physics.ucsd.edu/splat/) · [Gerasimov SAND models](https://romanger.com/models.html)


## Included files

| File | Label / parameters | Provenance |
| --- | --- | --- |
| spex-L0.txt | Optical L0, reported near-infrared L1±1 | 2MASP J0345432+254023, Burgasser & McElwain 2006, AJ 131, 1007 |
| spex-T4.txt | Near-infrared T4 | 2MASSI J2254188+312349, Burgasser et al. 2004, AJ 127, 2856 |
| SAND_z-0.35_a0.2_t1200_g5.0_gold.fits | 1200 K, log g 5.0, [M/H] −0.35, α 0.2 | Gerasimov public SAND archive, recommended/gold |
| SAND_z-2.2_a0.35_t1200_g5.0_gold.fits | 1200 K, log g 5.0, [M/H] −2.2, α 0.35 | Gerasimov public SAND archive, recommended/gold |

The SAND FITS adapter reads the Emergent spectrum table with Wavelength in AA and Flux density in ERG/S/CM2/AA. It converts the wavelength axis to micrometers and takes the median in 0.005 µm bins over approximately 1.05–2.40 µm. This binning is a classroom simplification. An instrument-matched line-spread-function convolution is needed for a calibrated research comparison.

The raw included files retain their original headers. The two SAND files were extracted from the public SAND.zip archive using HTTP byte ranges and ZIP metadata, preserving their original FITS bytes. The extracted files passed the ZIP CRC check. The archive was linked from Gerasimov's models page and retrieved on December 6, 2026.

[Public SAND archive folder](https://drive.google.com/drive/folders/1jV3sBOaDZ-Up0LUscisKV2iPjB03feSm) · [SpeX T4 data](https://cass.ucsd.edu/~ajb/browndwarfs/spexprism/spectra/spex-prism_2MASSIJ2254188%2B312349_20030918_BUR04B.txt) · [SpeX L0 data](https://www.cass.ucsd.edu/~ajb/browndwarfs/spexprism/spectra/spex-prism_2MASPJ0345432%2B254023_20030905_BUR06B.txt)

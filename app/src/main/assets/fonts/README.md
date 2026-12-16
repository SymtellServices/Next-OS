# Typeface sources

All three families are bundled locally under SIL OFL 1.1. The adjacent text files contain the original notices and license terms. No runtime font service is needed.

* [Manrope 4.505](https://github.com/google/fonts/tree/main/ofl/manrope) supplies body and label text. The 400 and 600 TTF files are static instances of Manrope[wght].ttf.
* [Space Grotesk 2.000](https://github.com/google/fonts/tree/main/ofl/spacegrotesk) supplies headings and numerals. The 500 and 700 TTF files are static instances of SpaceGrotesk[wght].ttf.
* [IBM Plex Mono 2.3](https://github.com/google/fonts/tree/main/ofl/ibmplexmono) supplies the terminal. The resource is the unmodified IBMPlexMono-Regular.ttf file.

The static instances use fontTools.varLib.instancer.instantiateVariableFont with the listed wght coordinate and updateFontNames=True. No glyphs have been subset. Android supplies fallback fonts for missing scripts.

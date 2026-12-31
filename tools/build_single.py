#!/usr/bin/env python3
"""Build Grid2026.html: the whole Java edition in one file (Three.js r128 and the compiled game inlined).

Usage:  python3 tools/build_single.py          (run from the repository root, after
                                                cd java && ./gradlew web:buildSite)
The page is java/web/build/site/index.html; lib/three.min.js and js/grid2026.js (the game, written in Java and
compiled by TeaVM) are put inside it, so the file works on its own (only the web fonts still load from Google Fonts,
exactly as on the site). The file starts with the version number and the full changelog.
"""
import pathlib, re
root = pathlib.Path(__file__).resolve().parent.parent
site = root / 'java/web/build/site'
version = re.search(r'VERSION = "([^"]+)"', (root / 'java/game/src/main/java/com/grid2026/ui/Page.java').read_text(encoding='utf-8')).group(1)
html = (site / 'index.html').read_text(encoding='utf-8')

def inline_js(m):
    code = (site / m.group(1)).read_text(encoding='utf-8')
    # a literal "</script" inside the code would end the inline script early; "<\/script" means the same in JS
    code = re.sub(r'</(script)', r'<\\/\1', code, flags=re.I)
    names = {'lib/three.min.js': 'Three.js r128（3D 繪圖函式庫）', 'lib/assets.js': '貼圖、樹木與人物（CC0 素材，見 CREDITS.md）', 'js/grid2026.js': '遊戲本體（Java 撰寫，TeaVM 編譯）'}
    banner = f'/* {"=" * 24} {names.get(m.group(1), m.group(1))} · {m.group(1)} {"=" * 24} */'
    return '<script>\n' + banner + '\n' + code + '\n</script>'

html, n = re.subn(r'<script src="((?:lib|js)/[^"?]+)(?:\?[^"]*)?"></script>', inline_js, html)
assert n == 3, f'expected 3 scripts, inlined {n}'
# the site downloads the team-radio voice (lib/radio.js) only when it is needed; a single file carries it from the start
voice = '<script>\n' + (site / 'lib/radio.js').read_text(encoding='utf-8') + '</script>\n'
at = html.index('<script>\n/* ')
html = html[:at] + voice + html[at:]
# home-screen install files and icons are not part of a single-file copy
html = re.sub(r'\s*<link rel="(?:manifest|icon|apple-touch-icon)"[^>]*>', '', html)
log = (root / 'CHANGELOG.md').read_text(encoding='utf-8').replace('--', '－－').replace('-->', '－>')
log = re.sub(r'^# .*\n+', '', log)
head = f'<!--\n  Grid 2026 · v{version}（單一檔案版，由 tools/build_single.py 從 Java 版網站產生）\n\n{log.strip()}\n-->\n'
html = html.replace('<!doctype html>', '<!doctype html>\n' + head, 1)
(root / 'Grid2026.html').write_text(html, encoding='utf-8')
print('Grid2026.html', version, len(html.encode('utf-8')), 'bytes')

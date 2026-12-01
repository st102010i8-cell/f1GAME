#!/usr/bin/env python3
"""Build Grid2026.html: the whole game in one file (CSS and every script inlined).

Usage:  python3 tools/build_single.py          (run from the repository root)
Three.js and the web fonts still load from their CDNs, exactly as in index.html.
The file starts with the version number and the full changelog.
"""
import pathlib, re
root = pathlib.Path(__file__).resolve().parent.parent
version = re.search(r"const VERSION='([^']+)'", (root / 'js/core.js').read_text(encoding='utf-8')).group(1)
# index.html loads every stylesheet / script with ?v=<version>, so a browser or home-screen copy that cached an older
# release fetches the new files after an update; keep those tags in step with VERSION
src = (root / 'index.html').read_text(encoding='utf-8')
html = re.sub(r'((?:href|src)="(?:css|js)/[^"?]+\.(?:css|js))(?:\?v=[^"]*)?"', lambda m: m.group(1) + '?v=' + version + '"', src)
if html != src:
    (root / 'index.html').write_text(html, encoding='utf-8')

def inline_css(m):
    return '<style>\n' + (root / m.group(1)).read_text(encoding='utf-8') + '\n</style>'
def inline_js(m):
    code = (root / m.group(1)).read_text(encoding='utf-8')
    assert '</script' not in code.lower(), m.group(1)
    return '<script>\n/* ---- ' + m.group(1) + ' ---- */\n' + code + '\n</script>'

html = re.sub(r'<link rel="stylesheet" href="(css/[^"?]+)(?:\?[^"]*)?">', inline_css, html)
html = re.sub(r'<script src="(js/[^"?]+)(?:\?[^"]*)?"></script>', inline_js, html)
# home-screen install files are not part of a single-file copy
html = re.sub(r'\s*<link rel="manifest"[^>]*>', '', html)
log = (root / 'CHANGELOG.md').read_text(encoding='utf-8').replace('--', '－－').replace('-->', '－>')
log = re.sub(r'^# .*\n+', '', log)
head = f'<!--\n  Grid 2026 · v{version}（單一檔案版，由 tools/build_single.py 從專案檔案產生）\n\n{log.strip()}\n-->\n'
html = html.replace('<!doctype html>', '<!doctype html>\n' + head, 1)
(root / 'Grid2026.html').write_text(html, encoding='utf-8')
print('Grid2026.html', version, len(html.encode('utf-8')), 'bytes')

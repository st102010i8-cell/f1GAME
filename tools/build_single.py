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

# the single file is read top to bottom by function: a table of contents, then each script under a banner naming its
# section. The scripts keep index.html's load order (each one uses what the ones before it define), so a section's
# files are not always next to each other; the contents list where each one is.
SECTIONS = [
    ('設定與存檔', ['js/settings.js', 'js/state.js']),
    ('輸入', ['js/input.js', 'js/fullscreen.js']),
    ('物理', ['js/carphys.js', 'js/physics.js']),
    ('AI', ['js/ai.js', 'js/formation.js']),
    ('Java 核心', ['js/core-java.js', 'js/corebridge.js']),
    ('賽道建構', ['js/data/tracks.js', 'js/core.js', 'js/track-scene.js', 'js/crowd.js', 'js/night.js']),
    ('場景與畫質', ['js/renderer.js', 'js/car-model.js', 'js/graphics.js', 'js/camera.js', 'js/track-preview.js',
               'js/garage-set.js', 'js/garage.js', 'js/crew.js']),
    ('HUD', ['js/hud.js']),
    ('選單與流程', ['js/screens.js', 'js/mobileflow.js', 'js/flow.js', 'js/main.js']),
    ('教學與引導', ['js/tutorial.js', 'js/guide.js']),
    ('音效', ['js/audio.js']),
]
SECTION_OF = {f: name for name, files in SECTIONS for f in files}
order = re.findall(r'<script src="(js/[^"?]+)', html)
missing = [f for f in order if f not in SECTION_OF]
assert not missing, 'scripts without a section: ' + ', '.join(missing)
def desc(f):
    m = re.search(r'/\* Grid 2026 — (.*?) \*/', (root / f).read_text(encoding='utf-8'))
    return m.group(1) if m else ''
toc = ['程式目錄（依功能分區；括號內是載入順序）']
for name, files in SECTIONS:
    toc.append(f'  【{name}】')
    toc += [f'    ({order.index(f) + 1:2d}) {f:24s} {desc(f)}' for f in files if f in order]
TOC = '<script>\n/*\n' + '\n'.join(toc) + '\n*/\n</script>\n'

def inline_css(m):
    return '<style>\n' + (root / m.group(1)).read_text(encoding='utf-8') + '\n</style>'
def inline_js(m):
    code = (root / m.group(1)).read_text(encoding='utf-8')
    assert '</script' not in code.lower(), m.group(1)
    f = m.group(1)
    banner = f'/* {"=" * 24} 【{SECTION_OF[f]}】 {f} {"=" * 24} */'
    return ('' if f != order[0] else TOC) + '<script>\n' + banner + '\n' + code + '\n</script>'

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

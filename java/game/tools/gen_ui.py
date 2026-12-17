#!/usr/bin/env python3
"""產生 ui/StyleSheet.java 與 ui/Markup.java。

原版的外觀全在 css/style.css 與 index.html 的標記裡。Java 版的 index.html 不放任何東西，所以把兩者原封不動
搬進 Java 字串（每段不超過 16000 字、各放在一個方法裡，因為 Java 的字串常數有長度上限，常數相加會被編譯器併成一個），由 Java 在啟動時注入網頁：
  - StyleSheet.css()：整份 css/style.css（外觀與原版逐字相同）。
  - Markup.race()：index.html 中比賽畫面的標記（<body> 之後到「TEAM SELECT」之前：3D 畫布、HUD、觸控按鈕）。
  - Markup.screens()：其餘畫面（「TEAM SELECT」到第一個 <script> 之前：車隊、選賽道、暫停、排行榜、結算、教學詢問、
    選賽道引導、全螢幕說明、設定）。載入畫面 #veil 不在這裡（Page 會先放）。
用法：python3 java/game/tools/gen_ui.py（在專案根目錄或任何地方執行皆可）。
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
OUT = Path(__file__).resolve().parent.parent / 'src/main/java/com/grid2026/ui'


def jstr(s):
    out = []
    for ch in s:
        o = ord(ch)
        if ch == '\\':
            out.append('\\\\')
        elif ch == '"':
            out.append('\\"')
        elif ch == '\n':
            out.append('\\n')
        elif ch == '\r':
            continue
        elif ch == '\t':
            out.append('\\t')
        elif o < 32:
            out.append('\\u%04x' % o)
        else:
            out.append(ch)
    return '"' + ''.join(out) + '"'


def chunks(text, n=16000):
    parts, cur = [], ''
    for line in text.splitlines(keepends=True):
        if len(cur) + len(line) > n and cur:
            parts.append(cur)
            cur = ''
        cur += line
    if cur:
        parts.append(cur)
    return parts


def write(cls, doc, methods):
    body = []
    for name, mdoc, text in methods:
        ps = chunks(text)
        consts = []
        for k, p in enumerate(ps):
            consts.append('    private static String %s%d() {\n        return %s;\n    }\n' % (name, k, jstr(p)))
        body.append(''.join(consts))
        body.append('    /** %s */\n    public static String %s() {\n        return %s;\n    }\n' % (
            mdoc, name, ' + '.join('%s%d()' % (name, k) for k in range(len(ps)))))
    src = ('package com.grid2026.ui;\n\n/**\n * %s\n *\n * <p>這個檔案由 java/game/tools/gen_ui.py 產生，請改原始檔再重新產生。\n */\n'
           'public final class %s {\n    private %s() {\n    }\n\n%s}\n') % (doc, cls, cls, '\n'.join(body))
    (OUT / (cls + '.java')).write_text(src, encoding='utf-8')
    print(cls, len(src), 'bytes')


css = (ROOT / 'css/style.css').read_text(encoding='utf-8')
html = (ROOT / 'index.html').read_text(encoding='utf-8')
a = html.index('<body>') + len('<body>')
b = html.index('<!-- TEAM SELECT -->')
race = html[a:b].strip('\n') + '\n'
c = html.index('<script', b)
rest = [ln for ln in html[b:c].splitlines(keepends=True) if 'id="veil"' not in ln]
screens = ''.join(rest).strip('\n') + '\n'
OUT.mkdir(parents=True, exist_ok=True)
write('StyleSheet', '全部畫面的樣式表（原版 css/style.css 原文），由 {@link com.grid2026.ui.Page} 注入網頁。',
      [('css', '整份樣式表。', css)])
write('Markup', '畫面標記（原版 index.html 的內容），由 {@link com.grid2026.ui.Page} 放進 body。',
      [('race', '比賽畫面：3D 畫布、計時塔、圈速、儀表、小地圖、號誌、輪胎、教學框、觸控按鈕與配置列。', race),
       ('screens', '選單畫面：車隊、選賽道、暫停、排行榜、結算、教學詢問、選賽道引導、全螢幕說明、設定。', screens)])

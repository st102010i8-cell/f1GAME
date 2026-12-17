#!/usr/bin/env python3
"""產生 src/main/java/com/grid2026/track/TrackGeo.java：賽道中心線座標與高低差（來源：專案根目錄的 js/data/tracks.js）。

用法：在 java/game 資料夾執行  python3 tools/gen_trackgeo.py
每條賽道的數字照原檔的順序寫成一個字串（逗號分隔），執行時再轉成 double[]：
Java 的一個方法最多 64 KB 位元碼，直接寫成陣列常數會超過，字串常數則沒有這個問題（每條賽道都遠小於 64 KB）。
數字原樣保留（整數座標、小數位數不變），所以和 JavaScript 版讀到的值完全相同。
"""
import json, re
from pathlib import Path

here = Path(__file__).resolve().parent
src = (here.parent.parent.parent / 'js/data/tracks.js').read_text(encoding='utf-8')

def grab(name):
    m = re.search(r'const ' + name + r'=(\{.*?\});\s*$', src, re.S | re.M)
    assert m, name
    raw = m.group(1)
    data = json.loads(raw)
    # 原樣保留每個數字的寫法：從原文切出每條賽道的陣列內容
    out = {}
    for k in data:
        mm = re.search(r'"' + re.escape(k) + r'":\[([^\]]*)\]', raw)
        out[k] = mm.group(1)
        assert [float(x) for x in out[k].split(',')] == [float(x) for x in data[k]], k
    return out

pts, elev = grab('TRACK_PTS'), grab('TRACK_ELEV')

def jstr(s):
    assert len(s.encode('utf-8')) < 65000
    return '"' + s + '"'

L = ['package com.grid2026.track;', '',
     '/**',
     ' * 賽道中心線座標（每兩個數一點：x, z，公尺）與高低差（沿賽道等距取樣，公尺）。',
     ' *',
     ' * <p>這個檔案由 java/game/tools/gen_trackgeo.py 從 js/data/tracks.js 產生（資料來源見 CREDITS.md：',
     ' * bacinger/f1-circuits 的線形、2025 年正賽遙測與地形資料的高度），請改原始資料再重新產生。',
     ' * 數字以字串保存（一條賽道一個字串），{@link #pts}／{@link #elev} 第一次用到時才轉成 double[]。',
     ' */',
     'public final class TrackGeo {',
     '    private TrackGeo() {', '    }', '']
L.append('    private static final String[] IDS = {' + ', '.join(jstr(k) for k in pts) + '};')
L.append('    private static final String[] PTS = {')
for k in pts:
    L.append('        ' + jstr(pts[k]) + ',')
L.append('    };')
L.append('    private static final String[] ELEV_IDS = {' + ', '.join(jstr(k) for k in elev) + '};')
L.append('    private static final String[] ELEV = {')
for k in elev:
    L.append('        ' + jstr(elev[k]) + ',')
L.append('    };')
L += ['',
      '    /** 中心線座標（x0, z0, x1, z1 …），沒有這條賽道時傳回 null。 */',
      '    public static double[] pts(String id) {',
      '        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return parse(PTS[i]);',
      '        return null;',
      '    }', '',
      '    /** 高低差（沿賽道等距、從起跑線開始的一圈），沒有資料時傳回 null（平地）。 */',
      '    public static double[] elev(String id) {',
      '        for (int i = 0; i < ELEV_IDS.length; i++) if (ELEV_IDS[i].equals(id)) return parse(ELEV[i]);',
      '        return null;',
      '    }', '',
      '    private static double[] parse(String s) {',
      '        int n = 1;',
      '        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == \',\') n++;',
      '        double[] a = new double[n];',
      '        int k = 0, st = 0;',
      '        for (int i = 0; i <= s.length(); i++) {',
      '            if (i == s.length() || s.charAt(i) == \',\') {',
      '                a[k++] = com.grid2026.util.JsMath.parse(s.substring(st, i));',
      '                st = i + 1;',
      '            }',
      '        }',
      '        return a;',
      '    }',
      '}', '']
out = here.parent / 'src/main/java/com/grid2026/track/TrackGeo.java'
out.write_text('\n'.join(L), encoding='utf-8')
print(out.name, len(pts), 'tracks,', len(elev), 'elevation profiles,', out.stat().st_size, 'bytes')

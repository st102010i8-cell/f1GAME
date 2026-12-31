#!/usr/bin/env python3
"""產生車隊無線電的中文語音 java/web/src/main/webapp/lib/radio.js（遊戲第一次要用時才下載）。

語音由開源的 Kokoro-82M v1.1-zh（Apache 2.0）合成，再加上無線電的音色；遊戲執行時不需要模型，也不連外部服務。
遊戲把畫面上的無線電文字拆成下面 LINES 的片段接起來唸（audio/Voice.java），數字用 0–99 等片段組成；
有任何一段拆不出來，就改用裝置自己的中文語音唸整句。**新增無線電文字時，在 LINES 加一行再跑一次就好。**

用法（模型約 350 MB，不放進 repo）：
  pip install sherpa-onnx numpy opencc-python-reimplemented     另外需要 ffmpeg
  curl -L https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-multi-lang-v1_1.tar.bz2 | tar xj
  python3 tools/build_radio.py kokoro-multi-lang-v1_1 [暫存資料夾]
合成過的句子留在暫存資料夾，再跑一次只合成新的。
"""
import base64, concurrent.futures as cf, hashlib, json, pathlib, subprocess, sys
import numpy as np

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / 'java/web/src/main/webapp/lib/radio.js'
SID, SPEED, TEMPO, RATE = 62, 1.0, 1.14, 16000  # 說話的人（zm 系列的男聲）、合成的語速（調快的話字頭會不清楚）、錄好再加快幾倍、輸出取樣率

D = '零一二三四五六七八九'
def zh(n):
    if n < 10: return D[n]
    if n < 100: return ('' if n < 20 else D[n // 10]) + '十' + (D[n % 10] if n % 10 else '')
    return {100: '一百', 200: '兩百', 300: '三百'}[n]
def cnt(n):
    return '兩' if n == 2 else zh(n)

# 畫面上的文字（一字不差，前後的標點與空白不用寫）→ 唸出來的句子；None = 照文字唸
LINES = {
    # 起跑、最後一圈、終點
    '燈號熄滅，衝！': None, '全部就位 — 準備起跑': '全部就位，準備起跑。', '最後一圈，全力推進！': None, '方格旗！比賽結束': '方格旗！比賽結束。',
    '自由練習。按暫停可以回到車庫': None,
    # 圈速、獎牌
    '個人最快圈': None, '全場最快圈': None, '賽道新紀錄': None, '再快': None,
    '拿到銅牌': None, '拿到銀牌': None, '拿到金牌': None, '秒就是銅牌': None, '秒就是銀牌': None, '秒就是金牌': None,
    # 輪胎、天氣
    '路面是濕的，乾胎會打滑，進站換': '路面是濕的，乾胎會打滑，進站換', '路面是乾的，雨胎磨得很快，進站換乾胎': None,
    '軟胎': None, '中性胎': None, '硬胎': None, '半雨胎': None, '全雨胎': None,
    'Box, box：輪胎壽命剩不到 40%，進站換新胎': 'Box, box! 輪胎壽命剩不到百分之四十，進站換新胎。',
    '輪胎剩不到 40%，最後一圈了，撐到終點': '輪胎剩不到百分之四十，最後一圈了，撐到終點。',
    # 進站
    '最後一圈': None, '每少一次罰 30 秒': '每少一次，罰三十秒。', '自動進站：交給車隊，保持雙手放鬆': '自動進站，交給車隊，保持雙手放鬆。',
    '收到，取消進站，維修道限速照常': None, '出站完成，換你開了': None, '新胎裝好了，出發！': None,
    # 電能
    '偵測點差距': None, '接下來一圈 OT 解鎖 350 kW': '接下來一圈，超車模式開放，三百五十千瓦。',
    '偵測點差距超過 1 秒，OT 回到 315 kW': '偵測點差距超過一秒，超車模式回到三百一十五千瓦。',
    '直道模式區 — 展開前後翼': '直道模式區，展開前後翼。', '電量偏低 — 鬆油或重煞來回收能量': '電量偏低，鬆油，或重踩煞車，來回收能量。',
    # 暖胎圈、計時賽
    '已停妥，等其他車就位': None, '回到起跑直道，停進自己的發車格': None, '電腦幫你停進發車格': None,
    '停太久，暫時交給電腦帶跑，踩油門可以接手': None, '換你開了：跟著前車，不可超車，回來停進自己的發車格': '換你開了。跟著前車，不可超車，回來停進自己的發車格。',
    '暖胎圈：電腦帶跑，踩油門、點一下畫面或按「接手」可以自己開': '暖胎圈，電腦帶跑。踩油門，點一下畫面，或按接手，可以自己開。',
    '暖胎圈：跟著前車繞一圈，不可超車，回來停進自己的發車格': '暖胎圈，跟著前車繞一圈，不可超車，回來停進自己的發車格。',
    '飛行圈，過線開始計時': None, '出維修道後自由暖胎，過線開始計時': None,
    # 判罰（RaceSession.ruleText）
    '出界了，回到賽道上': None, '直道': None, '出界': None, '一直開在界線外': None, '抄捷徑，省下': None, '公尺': None, '界線外超過': None,
    '沒有讓回位置': None, '搶跑：紅燈還亮著就離開停車位置': '搶跑！紅燈還亮著，就離開停車位置。', '維修道超速': '維修道超速，時速', 'km/h': '公里',
    '只警告不罰秒': '只警告，不罰秒。', '第 5 次，黑白旗：再犯罰 3 秒': '第五次，黑白旗。再犯，罰三秒。', '在界線外過線，這一圈不計': None, '這一圈不計': None,
    '推出賽道，不追究': None, '被推出賽道，不追究': None, '被': None, '閃避事故車，不追究': None, '失控出界，已經損失時間，不追究': None, '累計': None,
    '界線外超車，請把位置還給': None, '8 秒內讓回就不罰': '八秒內讓回，就不罰。', '位置已經讓回去，不罰': '位置已經讓回去，不罰。', '對方已經離開，不用讓了': None, '前車': None,
    # 排位賽（alpha.101）與比賽中變天（alpha.102）
    '排位賽，過線開始計時，全力跑一圈': None, '天氣預報': None, '約': None,
    '下小雨': None, '下雨': None, '下大雨': None, '雨停': None, '雷達看到雨雲，大約': None, '秒後開始下雨': None,
    '開始飄小雨了，路面會慢慢變濕': None, '開始下大雨了，路面會越來越滑': None, '雨停了，路面慢慢變乾': None, '路面變了，但是只剩最後一圈，小心開完': None,
    '以現在的路面': None, '以現在的路面，乾胎': None, '以現在的路面，半雨胎': None, '以現在的路面，全雨胎': None, '乾胎': None, '比你的': None, '快了，看你要不要進站': None,
    # 安全車（alpha.104）
    '的車故障，正在靠邊停': None, '黃旗：前面有車停在賽道上，小心通過': '黃旗！前面有車停在賽道上，小心通過。', '安全車出動！': None, '停在賽道上': None, '有車停在賽道上': None,
    '全場減速，不可超車': None, '安全車期間進站損失的時間比較少，可以考慮進站': None, '安全車這一圈進站，過起跑線後才能超車': None, '綠旗！比賽重新開始，衝！': None,
    '安全車期間不可超車，請把位置還給': None, '不可以超過安全車，請讓它回到前面': None, '安全車期間超過': None,
    # 單位（其他組合用）
    '秒': None, '次': None, '圈': None, '第': None, '彎': None, '罰': None, '等': None, '台': None, '分': None, '點': None,
}
LINES['兩'] = None
for n in (1, 2): LINES[f'#{n}分'] = f'{cnt(n)}分'
for t in ('半雨胎', '全雨胎'): LINES[f'路面是濕的，乾胎會打滑，進站換{t}'] = None  # 整句錄比較清楚
for n in range(1, 13):
    LINES[f'超車成功，現在 P{n}'] = f'超車成功，現在第{zh(n)}。'
    LINES[f'前面有車退賽，現在 P{n}'] = f'前面有車退賽，現在第{zh(n)}。'
    LINES[f'前車進站，現在 P{n}'] = f'前車進站，現在第{zh(n)}。'
for n in range(1, 28): LINES[f'第 {n} 彎'] = f'第{zh(n)}彎'
for n in range(1, 21): LINES[f'第 {n} 次'] = f'第{zh(n)}次'
for n in range(1, 21): LINES[f'第 {n} 圈'] = f'第{zh(n)}圈'
for n in range(1, 5): LINES[f'第 {n} 次警告'] = f'第{zh(n)}次警告'
for n in range(1, 21): LINES[f'還剩 {n} 圈'] = f'還剩{cnt(n)}圈'
for n in range(0, 4):
    LINES[f'還要進站 {n} 次'] = f'還要進站{cnt(n)}次'
    LINES[f'規定進站 {n} 次'] = f'規定進站{cnt(n)}次'
    LINES[f'只進站 {n} 次'] = f'只進站{cnt(n)}次'
for n in (3, 5, 10, 30, 60): LINES[f'罰 {n} 秒'] = f'罰{zh(n)}秒'
for n in [*range(100), 100, 200, 300]: LINES[f'#{n}'] = zh(n)
import re
for m in re.findall(r'new String\[\]\{((?:"[^"]+"(?:, )?)+)\}, "', (ROOT / 'java/game/src/main/java/com/grid2026/car/Team.java').read_text(encoding='utf-8')):
    for name in re.findall(r'"([^"]+)"', m): LINES[name] = name.split()[-1]  # 車手只唸姓
# 模型字典裡沒有的姓：音標（格式和 lexicon-us-en.txt 相同）。新車手的姓不在字典裡時會印出 OOV，要在這裡補一行
NAMES = {'ostrander': 'ˈɔstɹændəɹ', 'rautio': 'ɹˈWtiO', 'varnier': 'vˈɑɹniə', 'brennan': 'bɹˈɛnən', 'lindqvist': 'lˈɪndkvɪst', 'anand': 'ˈɑnənd',
         'fairweather': 'fˈɛɹwˌɛðəɹ', 'petrov': 'pˈɛtɹɑf', 'calloway': 'kˈæləwˌA', 'takahara': 'tˌɑkəhˈɑɹə'}
SAY = {k: v or k for k, v in LINES.items()}


def synth(job):
    model, cache, texts = job
    import sherpa_onnx as so
    from opencc import OpenCC
    m, cc = model + '/', OpenCC('t2s')
    kok = so.OfflineTtsKokoroModelConfig(model=m + 'model.onnx', voices=m + 'voices.bin', tokens=m + 'tokens.txt', data_dir=m + 'espeak-ng-data',
                                         dict_dir=m + 'dict', lexicon=m + 'lexicon-us-en.txt,' + str(cache / 'names.txt') + ',' + m + 'lexicon-zh.txt')
    tts = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(kokoro=kok, num_threads=1)))
    for t in texts:
        a = tts.generate(cc.convert(t), sid=SID, speed=SPEED)
        tmp = wav(cache, t).with_suffix('.tmp.npy')
        np.save(tmp, np.array([a.sample_rate, *a.samples], np.float32))
        tmp.rename(wav(cache, t))


def wav(cache, t):
    return cache / (hashlib.sha1(f'{SID}|{SPEED}|{t}'.encode()).hexdigest()[:16] + '.npy')


def edges(x, sr, thr=0.006):
    """聲音開始與結束的位置（10 毫秒一格，頭尾各多留一點）。"""
    h = sr // 100
    e = np.array([np.sqrt(np.mean(x[i:i + h] ** 2)) for i in range(0, max(1, len(x) - h), h)])
    on = np.nonzero(e > thr * max(e.max(), 1e-6))[0]
    return max(0, (on[0] - 2) * h), min(len(x), (on[-1] + 3) * h)


def encode(cache, t):
    d = np.load(wav(cache, t))
    sr, x = int(d[0]), d[1:]
    a, b = edges(x, sr)
    x = x[a:b]
    loud = x[np.abs(x) > 0.02]
    x = x * (0.12 / max(1e-4, np.sqrt(np.mean(loud ** 2)))) if len(loud) else x
    n = min(len(x) // 4, sr // 200)
    x[:n] *= np.linspace(0, 1, n)
    x[-n:] *= np.linspace(1, 0, n)
    # 無線電的音色：只留 320–4200 Hz、壓縮大小聲、輕微失真
    fx = f'atempo={TEMPO},highpass=f=320,highpass=f=320,lowpass=f=4200,acompressor=threshold=0.08:ratio=5:attack=4:release=60:makeup=2.2,asoftclip=type=tanh:threshold=0.7,alimiter=limit=0.9:level=0'
    p = subprocess.run(['ffmpeg', '-v', 'error', '-f', 'f32le', '-ar', str(sr), '-ac', '1', '-i', '-', '-af', fx, '-ar', str(RATE), '-c:a', 'libmp3lame', '-b:a', '24k',
                        '-map_metadata', '-1', '-f', 'mp3', '-'], input=x.astype('<f4').tobytes(), stdout=subprocess.PIPE, check=True)
    return p.stdout, round(len(x) / sr / TEMPO * 1000)


def main():
    model, cache = sys.argv[1], pathlib.Path(sys.argv[2] if len(sys.argv) > 2 else '/tmp/radio-cache')
    cache.mkdir(parents=True, exist_ok=True)
    (cache / 'names.txt').write_text(''.join(f'{k} {" ".join(v)}\n' for k, v in NAMES.items()), encoding='utf-8')
    todo = sorted({t for t in SAY.values() if not wav(cache, t).exists()}, key=len)
    print(len(SAY), '段，要合成', len(todo), '段', flush=True)
    if todo:
        with cf.ProcessPoolExecutor(4) as ex: list(ex.map(synth, [(model, cache, todo[i::4]) for i in range(4)]))
    with cf.ThreadPoolExecutor(4) as ex: enc = dict(zip(SAY, ex.map(lambda t: encode(cache, t), SAY.values())))
    blob, idx = b'', {}
    for k, (mp3, ms) in enc.items():
        idx[k] = [len(blob), len(mp3), ms]
        blob += mp3 + bytes(-len(mp3) % 3)  # 每段從 3 的倍數開始，base64 可以單獨切出來解
    OUT.write_text('/* 車隊無線電的中文語音，由 tools/build_radio.py 產生；語音模型 Kokoro-82M v1.1-zh（Apache 2.0），見 CREDITS.md */\nwindow.G26R={k:'
                   + json.dumps(idx, ensure_ascii=False, separators=(',', ':')) + ',d:"' + base64.b64encode(blob).decode() + '"};\n', encoding='utf-8')
    print(OUT.name, round(OUT.stat().st_size / 1e6, 2), 'MB，', round(sum(v[2] for v in idx.values()) / 1000), '秒')


if __name__ == '__main__':
    main()

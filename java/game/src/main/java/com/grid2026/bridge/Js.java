package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * 一般的 JavaScript 物件操作（建立物件、讀寫屬性、陣列、時間、主控台）。
 * 只有 bridge 套件可以寫 JavaScript 片段；其他套件透過這裡與 {@link Three}、{@link Dom} 等綁定類別使用瀏覽器功能。
 */
public final class Js {
    private Js() {
    }

    /** 無參數的回呼。 */
    @JSFunctor
    public interface Fn extends JSObject {
        void call();
    }

    /** 帶一個數字參數的回呼（requestAnimationFrame 的時間戳記）。 */
    @JSFunctor
    public interface NumFn extends JSObject {
        void call(double t);
    }

    @JSBody(script = "return {};")
    public static native JSObject obj();

    @JSBody(script = "return [];")
    public static native JSObject arr();

    @JSBody(params = {"a", "v"}, script = "a.push(v);")
    public static native void push(JSObject a, JSObject v);

    @JSBody(params = {"a", "v"}, script = "a.push(v);")
    public static native void pushNum(JSObject a, double v);

    @JSBody(params = {"a"}, script = "return a.length;")
    public static native int len(JSObject a);

    @JSBody(params = {"a", "i"}, script = "return a[i];")
    public static native JSObject at(JSObject a, int i);

    @JSBody(params = {"o", "k", "v"}, script = "o[k]=v;")
    public static native void set(JSObject o, String k, double v);

    /** 刪掉物件的一個欄位（3.4）。 */
    @JSBody(params = {"o", "k"}, script = "if(o)delete o[k];")
    public static native void del(JSObject o, String k);

    @JSBody(params = {"o", "k", "v"}, script = "o[k]=v;")
    public static native void set(JSObject o, String k, String v);

    @JSBody(params = {"o", "k", "v"}, script = "o[k]=v;")
    public static native void set(JSObject o, String k, boolean v);

    @JSBody(params = {"o", "k", "v"}, script = "o[k]=v;")
    public static native void set(JSObject o, String k, JSObject v);

    @JSBody(params = {"o", "k"}, script = "return o[k];")
    public static native JSObject get(JSObject o, String k);

    @JSBody(params = {"o", "k"}, script = "var v=o[k];return typeof v==='number'?v:NaN;")
    public static native double num(JSObject o, String k);

    @JSBody(params = {"o", "k"}, script = "var v=o[k];return v==null?null:String(v);")
    public static native String str(JSObject o, String k);

    @JSBody(params = {"o", "k"}, script = "return !!o[k];")
    public static native boolean bool(JSObject o, String k);

    @JSBody(params = {"o", "k"}, script = "return o[k]!==undefined&&o[k]!==null;")
    public static native boolean has(JSObject o, String k);

    /** Date.now()（毫秒）。 */
    @JSBody(script = "return Date.now();")
    public static native double dateNow();

    /** 今天是 1970-01-01 起的第幾天（這台裝置的時區）。 */
    @JSBody(script = "var d=new Date();return Math.round(Date.UTC(d.getFullYear(),d.getMonth(),d.getDate())/864e5);")
    public static native double localDay();

    /** 第幾天 → 「1 月 1 日」。 */
    @JSBody(params = {"n"}, script = "var d=new Date(n*864e5);return (d.getUTCMonth()+1)+' 月 '+d.getUTCDate()+' 日';")
    public static native String dayText(int n);

    /** 物件陣列依 t 由小到大排序（穩定）、只留前 keep 筆，傳回 e 的位置（不在其中為 -1；排行榜用）。 */
    @JSBody(params = {"a", "e", "keep"}, script = "a.sort(function(x,y){return x.t-y.t});a.length=Math.min(a.length,keep);return a.indexOf(e);")
    public static native int sortByTKeep(JSObject a, JSObject e, int keep);

    /** 傳回字串的函式（給自動測試讀狀態）。 */
    @JSFunctor
    public interface StrFn extends JSObject {
        String call();
    }

    /** 全域函式 name()（自動測試讀遊戲狀態用）。 */
    @JSBody(params = {"name", "f"}, script = "window[name]=function(){return JSON.parse(f())};")
    public static native void globalFn(String name, StrFn f);

    /** 收一個字串、傳回字串的函式（自動測試直接推進物理用）。 */
    @JSFunctor
    public interface StrArgFn extends JSObject {
        String call(String a);
    }

    /** 全域函式 name(a)：傳回原樣的字串。 */
    @JSBody(params = {"name", "f"}, script = "window[name]=function(a){return f(String(a))};")
    public static native void globalFnArg(String name, StrArgFn f);

    @JSBody(params = {"o"}, script = "return String(o);")
    public static native String asString(JSObject o);

    /**
     * 3.5.2：這個瀏覽器現在能不能取得 WebGL（webgl2 或 webgl；用暫時的畫布試，不碰 #gl），試完立刻放掉那個繪圖環境。
     */
    @JSBody(script = "try{var c=document.createElement('canvas');c.width=c.height=1;var g=c.getContext('webgl2')||c.getContext('webgl')||c.getContext('experimental-webgl');"
            + "if(!g)return false;var x=g.getExtension('WEBGL_lose_context');if(x)x.loseContext();return true}catch(e){return false}")
    public static native boolean webglOk();

    /** 3.5.2：從 JavaScript 丟出一個錯誤（測試用：確認 Java 這邊接得到）。 */
    @JSBody(params = {"m"}, script = "throw new Error(m);")
    public static native void throwError(String m);

    @JSBody(params = {"e"}, script = "return e&&e.stack?String(e.stack):'';")
    private static native String stackOf(JSObject e);

    /** 3.5.2：Java 接到的錯誤在 JavaScript 那邊的呼叫堆疊（沒有時是空字串）。 */
    public static String stack(Throwable e) {
        try {
            JSObject o = org.teavm.jso.JSExceptions.getJSException(e);
            return o == null ? "" : stackOf(o);
        } catch (Throwable x) {
            return "";
        }
    }

    @JSBody(script = "return navigator.userAgent;")
    public static native String userAgent();

    /** o[k] === false（原版的 「!==false」 判斷：沒有這個欄位時當成開啟）。 */
    @JSBody(params = {"o", "k"}, script = "return o[k]===false;")
    public static native boolean isFalse(JSObject o, String k);

    /** 手機震動圖樣（毫秒陣列，例如 [40,30,90]）。 */
    @JSBody(params = {"p"}, script = "try{if(navigator.vibrate)navigator.vibrate(p)}catch(e){}")
    public static native void vibrateP(@org.teavm.jso.JSByRef int[] p);

    @JSBody(params = {"o"}, script = "return o===undefined||o===null;")
    public static native boolean isNull(JSObject o);

    @JSBody(params = {"o"}, script = "return o!=null&&typeof o==='object'&&!Array.isArray(o);")
    public static native boolean isPlainObject(JSObject o);

    @JSBody(params = {"o"}, script = "return Array.isArray(o);")
    public static native boolean isArray(JSObject o);

    @JSBody(params = {"o"}, script = "return Object.keys(o).join('\\n');")
    private static native String keysJoined(JSObject o);

    /** 物件自己的屬性名稱。 */
    public static String[] keys(JSObject o) {
        String s = keysJoined(o);
        return s.isEmpty() ? new String[0] : com.grid2026.util.Str.split(s, '\n');
    }

    /** Object.assign 的淺層複製：把 src 的屬性一個一個寫進 dst。 */
    @JSBody(params = {"dst", "src"}, script = "return Object.assign(dst,src);")
    public static native JSObject assign(JSObject dst, JSObject src);

    @JSBody(script = "return performance.now();")
    public static native double now();

    @JSBody(params = {"f"}, script = "return requestAnimationFrame(f);")
    public static native int raf(NumFn f);

    @JSBody(params = {"f", "ms"}, script = "return setTimeout(f,ms);")
    public static native int timeout(Fn f, double ms);

    @JSBody(params = {"m"}, script = "console.info(m);")
    public static native void info(String m);

    @JSBody(params = {"m"}, script = "console.error(m);")
    public static native void error(String m);

    @JSBody(params = {"m"}, script = "console.warn(m);")
    public static native void warn(String m);

    /** 網址參數（?seed=123 之類），沒有時傳回 null。 */
    @JSBody(params = {"k"}, script = "var v=new URLSearchParams(location.search).get(k);return v==null?null:v;")
    public static native String query(String k);

    /** 手機震動（不支援時什麼都不做）。 */
    @JSBody(params = {"ms"}, script = "try{if(navigator.vibrate)navigator.vibrate(ms)}catch(e){}")
    public static native void vibrate(int ms);

    /** 數字照 JS 的 toFixed 格式化（Java 的 String.format 在網頁裡很重）。 */
    @JSBody(params = {"v", "d"}, script = "return v.toFixed(d);")
    public static native String fixed(double v, int d);

    /** 把全域變數 name 設成 v（給自動測試讀遊戲狀態用）。 */
    @JSBody(params = {"name", "v"}, script = "window[name]=v;")
    public static native void global(String name, JSObject v);

    /** 系統設定「減少動態效果」（prefers-reduced-motion: reduce）。 */
    @JSBody(script = "try{return !!(window.matchMedia&&matchMedia('(prefers-reduced-motion: reduce)').matches)}catch(e){return false}")
    public static native boolean reducedMotion();

    /** 開始下載一個字型（document.fonts.load；不支援時什麼都不做）。 */
    @JSBody(params = {"spec"}, script = "try{if(document.fonts)document.fonts.load(spec)}catch(e){}")
    public static native void fontLoad(String spec);

    /** 字型已經可以用了嗎（document.fonts.check；不支援時當作可以）。 */
    @JSBody(params = {"spec"}, script = "try{return !document.fonts||document.fonts.check(spec)}catch(e){return true}")
    public static native boolean fontReady(String spec);

    /** isFinite(o[k])（JS 的寬鬆轉型，排行榜讀舊存檔用）。 */
    @JSBody(params = {"o", "k"}, script = "return o!=null&&isFinite(o[k]);")
    public static native boolean finite(JSObject o, String k);

    /** +o[k]（沒有時 NaN）。 */
    @JSBody(params = {"o", "k"}, script = "var v=o==null?undefined:o[k];return v===undefined?NaN:+v;")
    public static native double numv(JSObject o, String k);

    /** o[k] 轉成字串（undefined／null 時傳回 null）。 */
    @JSBody(params = {"o", "k"}, script = "var v=o==null?null:o[k];return v==null?null:String(v);")
    public static native String strv(JSObject o, String k);

    /** o[k] 是否為真（JS 的 truthy）。 */
    @JSBody(params = {"o", "k"}, script = "return !!(o!=null&&o[k]);")
    public static native boolean truthy(JSObject o, String k);

    /** 分段時間文字（原 (r.s||[]).map(x=>(+x).toFixed(2)).join(' / ')）。 */
    @JSBody(params = {"o"}, script = "return (o.s||[]).map(function(x){return (+x).toFixed(2)}).join(' / ');")
    public static native String secText(JSObject o);

    /** 設定代碼（原 cfgCode）：grid26.settings 的輔助、調校、按鍵、觸控版面、車手名稱與車號，JSON 再 base64，前面加 G26.。 */
    @JSBody(params = {"st", "name", "gh"}, script = "return 'G26.'+btoa(unescape(encodeURIComponent(JSON.stringify({v:1,assist:st.assist,setup:st.setup,keys:st.keys,"
            + "touchLayout:st.touchLayout||null,touchLayoutM:st.touchLayoutM||null,name:name||'',num:localStorage.getItem('grid26.num')||'',ghosts:gh||undefined,"
            + "data:(function(){var d={},i,k;try{for(i=0;i<localStorage.length;i++){k=localStorage.key(i);if(/^grid26\\.(ach$|career$|career\\.season$|season$|daily$|lb\\.|tt\\.)/.test(k))d[k]=localStorage.getItem(k)}}catch(e){}return d})()}))));")
    public static native String cfgCode(JSObject st, String name, JSObject gh);

    /** 3.6：設定代碼裡的幽靈車（賽道 id → 存檔原文；沒有時 null）。 */
    @JSBody(params = {"txt"}, script = "try{var o=JSON.parse(decodeURIComponent(escape(atob(String(txt).trim().replace(/^G26\\./,'')))));return o&&o.ghosts||null}catch(e){return null}")
    public static native JSObject cfgGhosts(String txt);

    /**
     * 套用設定代碼（原 cfgApply）：成功時寫回 grid26.settings（保留存檔裡其他欄位、按鍵合併）與 grid26.name、grid26.num，傳回 true。
     */
    @JSBody(params = {"txt"}, script = "try{var o=JSON.parse(decodeURIComponent(escape(atob(String(txt).trim().replace(/^G26\\./,'')))));"
            + "if(!o||typeof o!=='object'||!o.assist)throw 0;var st=null;try{st=JSON.parse(localStorage.getItem('grid26.settings')||'null')}catch(e){}"
            + "var keep=st&&typeof st==='object'&&!Array.isArray(st)?st:{};"
            + "localStorage.setItem('grid26.settings',JSON.stringify(Object.assign({},keep,{assist:o.assist,setup:o.setup||{},keys:Object.assign({},keep.keys&&typeof keep.keys==='object'?keep.keys:{},o.keys||{}),"
            + "touchLayout:o.touchLayout||undefined,touchLayoutM:o.touchLayoutM||undefined})));"
            + "if(typeof o.name==='string')localStorage.setItem('grid26.name',o.name.slice(0,16));if(typeof o.num==='string'&&/^[0-9]{0,2}$/.test(o.num))localStorage.setItem('grid26.num',o.num);return true}catch(e){return false}")
    public static native boolean cfgApply(String txt);

    /**
     * 代碼裡的生涯、錦標賽與排行榜（4.0.0-alpha.47）：只補這台裝置沒有的，已經有的不蓋掉。
     * 傳回位元：1 = 匯入生涯、2 = 保留這台裝置的生涯、4 = 匯入排行榜、8 = 匯入成就（和這台裝置的合併）、16 = 匯入每日挑戰（留比較新的，最長與總天數取大的）。
     */
    @JSBody(params = {"txt"}, script = "try{var d=JSON.parse(decodeURIComponent(escape(atob(String(txt).trim().replace(/^G26\\./,''))))).data,L=localStorage,r=0,k;if(!d||typeof d!=='object')return 0;"
            + "var C='grid26.career',mine=L.getItem(C)!=null;for(k in d){if(typeof d[k]!=='string')continue;"
            + "if(k===C||k===C+'.season'){if(mine){if(d[C]!==L.getItem(C))r|=2}else if(typeof d[C]==='string'){L.setItem(k,d[k]);r|=1}}"
            + "else if(k==='grid26.ach'){var a=(L.getItem(k)||'').split(',').filter(Boolean),n=a.length;d[k].split(',').forEach(function(x){if(/^([a-z]+|b[fq][0-9]{1,2})$/.test(x)&&a.indexOf(x)<0){a.push(x);if(!/[0-9]/.test(x))r|=8}});if(a.length>n)L.setItem(k,a.join(','))}"
            + "else if(k==='grid26.daily'){if(!/^1(;[0-9]{1,6}){5}$/.test(d[k]))continue;var m=(L.getItem(k)||'').split(';').map(Number),y=d[k].split(';').map(Number),z=m.length<6||y[1]>m[1]?y:m;if(m.length>5){z=z.slice();z[3]=Math.max(m[3],y[3]);z[4]=Math.max(m[4],y[4])}if(z.join(';')!==m.join(';')){L.setItem(k,z.join(';'));r|=16}}"
            + "else if(/^grid26\\.(season$|lb\\.|tt\\.)/.test(k)&&L.getItem(k)==null){L.setItem(k,d[k]);if(k!=='grid26.season')r|=4}}return r}catch(e){return 0}")
    public static native int cfgData(String txt);

    /** 複製文字到剪貼簿（成功 ok，失敗或不支援 no）。 */
    @JSBody(params = {"t", "ok", "no"}, script = "try{navigator.clipboard.writeText(t).then(function(){ok()},function(){no()})}catch(e){no()}")
    public static native void copyText(String t, Fn ok, Fn no);

    /** 收一個字串的函式。 */
    @JSFunctor
    public interface TextFn extends JSObject {
        void call(String s);
    }

    /** 網站上現在的版本（version.json，不走快取）；離線、讀不到、用檔案直接開啟時不會呼叫 f。 */
    @JSBody(params = {"f"}, script = "if(location.protocol==='file:'||!window.fetch)return;try{fetch('version.json?t='+Date.now(),{cache:'no-store'}).then(function(r){return r.ok?r.json():null})"
            + ".then(function(o){if(o&&typeof o.version==='string')f(o.version)}).catch(function(){})}catch(e){}")
    public static native void siteVersion(TextFn f);

    /** 重新抓一次這個網頁（換掉快取裡的舊首頁）再重新載入；抓不到或超過 6 秒也照樣重新載入。 */
    @JSBody(script = "var d=0,go=function(){if(!d){d=1;location.reload()}};setTimeout(go,6000);try{fetch(location.href.split('#')[0],{cache:'reload'}).then(function(r){return r.text()}).then(go,go)}catch(e){go()}")
    public static native void refreshPage();

    /** 只在這個分頁記得的值（sessionStorage；不能用時傳回 null、寫入不做事）。 */
    @JSBody(params = {"k"}, script = "try{return sessionStorage.getItem(k)}catch(e){return null}")
    public static native String tabGet(String k);

    @JSBody(params = {"k", "v"}, script = "try{sessionStorage.setItem(k,v)}catch(e){}")
    public static native void tabSet(String k, String v);

    /** 換成另一組網址參數並重新載入（"?a=1"；空字串 = 不帶參數）。 */
    @JSBody(params = {"q"}, script = "location.href=location.pathname+q;")
    public static native void search(String q);

    /** 重新載入頁面。 */
    @JSBody(script = "location.reload();")
    public static native void reload();

    /** JS 的 parseFloat（null、空字串、不是數字 → NaN）。 */
    @JSBody(params = {"s"}, script = "return parseFloat(s);")
    public static native double parseFloat(String s);

    /** JS 的 String(n)（0.975 → "0.975"、3 → "3"）。 */
    @JSBody(params = {"n"}, script = "return String(n);")
    public static native String numStr(double n);

    @JSBody(params = {"a", "i"}, script = "a[i]=null;")
    public static native void setNull(JSObject a, int i);

    @JSBody(params = {"a", "i", "v"}, script = "a[i]=v;")
    public static native void setStr(JSObject a, int i, String v);

    /** 是不是同一個 JS 物件（===）。 */
    @JSBody(params = {"a", "b"}, script = "return a===b;")
    public static native boolean same(JSObject a, JSObject b);
}

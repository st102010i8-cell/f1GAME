package com.grid2026.bridge;

import org.teavm.jso.JSBody;

/**
 * 車隊無線電的語音檔 lib/radio.js（tools/build_radio.py 產生；單一檔案版已經內嵌）的下載、解碼與播放，以及裝置自己的中文語音（備用）。
 * 語音包：G26R.k[文字] = [位置, 位元組, 毫秒]，G26R.d = 全部 MP3 接起來的 base64。
 */
public final class RadioClips {
    private RadioClips() {
    }

    /** 開始下載（只下載一次）；下載失敗的話下次呼叫再試。 */
    @JSBody(params = {"url"}, script = "if(window.G26R||window.__g26RL)return;var s=document.createElement('script');window.__g26RL=1;s.async=true;s.src=url;"
            + "s.onerror=function(){window.__g26RL=0;window.__g26RF=1;s.parentNode.removeChild(s)};document.head.appendChild(s);")
    public static native void load(String url);

    @JSBody(script = "return !!window.G26R;")
    public static native boolean ready();

    @JSBody(script = "return !!window.__g26RF;")
    public static native boolean failed();

    /** 這個片段有幾毫秒；沒有這個片段是 −1。 */
    @JSBody(params = {"key"}, script = "var K=window.G26R&&G26R.k;return K&&Object.prototype.hasOwnProperty.call(K,key)?K[key][2]:-1;")
    public static native int ms(String key);

    /**
     * 依序播放：keys 用換行分開，gaps 是每一段後面停幾秒（用逗號分開）；前面加一聲提示音，全程有很小的底噪。
     * 每段解碼後自己找聲音的開頭（各瀏覽器解 MP3 時補的空白長度不同）。新的一句會取代還沒播完的。
     */
    @JSBody(params = {"ac", "out", "noise", "keys", "gaps", "vol"}, script = "var R=G26R,L=keys.split('\\n'),P=gaps.split(','),C=R.c||(R.c={}),need=0,me,i;"
            + "me=R.n=(R.n||0)+1;if((R.q||0)>90){C=R.c={};R.q=0}"
            + "var go=function(){if(R.n!==me)return;var t=ac.currentTime+0.03,g=ac.createGain(),N=[],o,e,s,b,f,j,x;g.gain.value=vol;g.connect(out);"
            + "o=ac.createOscillator();e=ac.createGain();o.type='sine';o.frequency.value=1250;e.gain.setValueAtTime(0,t);e.gain.linearRampToValueAtTime(0.1,t+0.008);e.gain.setValueAtTime(0.1,t+0.07);e.gain.linearRampToValueAtTime(0,t+0.085);"
            + "o.connect(e);e.connect(g);o.start(t);o.stop(t+0.1);N.push(o);x=t+0.16;"
            + "for(j=0;j<L.length;j++){b=C[L[j]];if(!b||!b.b)continue;s=ac.createBufferSource();s.buffer=b.b;s.connect(g);s.start(x,b.o,b.d);N.push(s);x+=b.d+(+P[j]||0)}"
            + "s=ac.createBufferSource();s.buffer=noise;s.loop=true;f=ac.createBiquadFilter();f.type='bandpass';f.frequency.value=2100;f.Q.value=0.7;e=ac.createGain();e.gain.setValueAtTime(0.03,t);e.gain.setValueAtTime(0.03,x+0.05);e.gain.linearRampToValueAtTime(0,x+0.09);"
            + "s.connect(f);f.connect(e);e.connect(g);s.start(t);s.stop(x+0.1);N.push(s);s.onended=function(){try{g.disconnect()}catch(z){}};R.g=g;R.N=N;R.u=x+0.1};"
            + "var one=function(k){var K=R.k[k],s=atob(R.d.substr(K[0]/3*4,Math.ceil(K[1]/3)*4)),a=new Uint8Array(K[1]),z=0,fin=function(b){if(z)return;z=1;if(b){var d=b.getChannelData(0),h=0,m=0,q;for(q=0;q<d.length;q++)if(Math.abs(d[q])>m)m=Math.abs(d[q]);"
            + "m*=0.006;while(h<d.length&&Math.abs(d[h])<m)h++;h=Math.max(0,h/b.sampleRate-0.02);C[k]={b:b,o:h,d:Math.min(K[2]/1000,b.duration-h)};R.q=(R.q||0)+1}if(--need===0)go()};"
            + "for(var i=0;i<a.length;i++)a[i]=s.charCodeAt(i);try{var p=ac.decodeAudioData(a.buffer,fin,function(){fin(null)});if(p&&p.catch)p.catch(function(){fin(null)})}catch(e){fin(null)}};"
            + "var W=[];for(i=0;i<L.length;i++)if(!C[L[i]]&&W.indexOf(L[i])<0)W.push(L[i]);need=W.length;if(!need)go();else for(i=0;i<W.length;i++)one(W[i]);")
    public static native void play(WebAudio.Ctx ac, WebAudio.Node out, WebAudio.Buffer noise, String keys, String gaps, double vol);

    /** 停掉正在唸的（30 毫秒淡出，不會有爆音）。 */
    @JSBody(params = {"ac"}, script = "var R=window.G26R;if(R){R.n=(R.n||0)+1;if(R.g){var t=ac?ac.currentTime:0;try{R.g.gain.setTargetAtTime(0,t,0.01);for(var i=0;i<R.N.length;i++)R.N[i].stop(t+0.05)}catch(e){}R.g=null;R.u=0}}"
            + "if(window.__g26RS){window.__g26RS=0;try{speechSynthesis.cancel()}catch(e){}}")
    public static native void stop(WebAudio.Ctx ac);

    /** 裝置自己的語音唸整句（語音包裡沒有的文字）；裝置沒有中文語音時傳回 false。 */
    @JSBody(params = {"text", "vol"}, script = "try{var S=window.speechSynthesis;if(!S)return false;var V=S.getVoices(),b=null,p=-1,i,l,q;for(i=0;i<V.length;i++){l=V[i].lang.replace('_','-').toLowerCase();"
            + "q=l.indexOf('zh-tw')===0||l.indexOf('zh-hant')===0||l.indexOf('cmn-hant')===0?3:l.indexOf('zh-hk')===0||l.indexOf('yue')===0?0:l.indexOf('zh')===0||l.indexOf('cmn')===0?1:-1;if(q>p){p=q;b=V[i]}}"
            + "if(!b)return false;var u=new SpeechSynthesisUtterance(text);u.voice=b;u.lang=b.lang;u.rate=1.15;u.volume=Math.min(1,vol);S.cancel();S.speak(u);window.__g26RS=1;return true}catch(e){return false}")
    public static native boolean device(String text, double vol);
}

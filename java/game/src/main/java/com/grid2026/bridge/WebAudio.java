package com.grid2026.bridge;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSObject;
import org.teavm.jso.JSProperty;

/** Web Audio 的綁定（引擎聲、回火、群眾聲用到的節點）。 */
public final class WebAudio {
    private WebAudio() {
    }

    public interface Param extends JSObject {
        @JSProperty
        void setValue(double v);

        void setTargetAtTime(double v, double t, double k);

        void setValueAtTime(double v, double t);

        void cancelScheduledValues(double t);

        void linearRampToValueAtTime(double v, double t);
    }

    public interface Node extends JSObject {
        void connect(JSObject dst);

        void disconnect();
    }

    public interface Osc extends Node {
        @JSProperty
        void setType(String t);

        @JSProperty
        Param getFrequency();

        void start();

        void start(double when);

        void stop(double when);
    }

    public interface Gain extends Node {
        @JSProperty
        Param getGain();
    }

    public interface Filter extends Node {
        @JSProperty
        void setType(String t);

        @JSProperty
        Param getFrequency();

        @JSProperty("Q")
        Param getQ();
    }

    public interface Shaper extends Node {
    }

    public interface Buffer extends JSObject {
    }

    public interface Source extends Node {
        @JSProperty
        void setBuffer(Buffer b);

        @JSProperty
        void setLoop(boolean v);

        void start(double when);

        void start(double when, double offset, double dur);
    }

    public interface Ctx extends JSObject {
        @JSProperty
        double getCurrentTime();

        @JSProperty
        double getSampleRate();

        @JSProperty
        String getState();

        @JSProperty
        JSObject getDestination();

        Osc createOscillator();

        Gain createGain();

        Filter createBiquadFilter();

        Shaper createWaveShaper();

        Source createBufferSource();
    }

    /** 新的 AudioContext（瀏覽器不支援時 null）。 */
    @JSBody(script = "try{var C=window.AudioContext||window.webkitAudioContext;return C?new C():null}catch(e){return null}")
    public static native Ctx create();

    @JSBody(params = {"ac"}, script = "try{ac.resume()}catch(e){}")
    public static native void resume(Ctx ac);

    @JSBody(params = {"ac"}, script = "try{ac.suspend()}catch(e){}")
    public static native void suspend(Ctx ac);

    /** 波形整形曲線（Float32Array 複製一份）。 */
    @JSBody(params = {"s", "c"}, script = "s.curve=new Float32Array(c);")
    public static native void curve(Shaper s, @JSByRef float[] c);

    /** 立刻停掉並拆開（已經停的不算錯）。 */
    @JSBody(params = {"n"}, script = "try{n.stop()}catch(e){}try{n.disconnect()}catch(e){}")
    public static native void stopNow(Node n);

    /** 單聲道緩衝區，內容從 Java 陣列複製。 */
    @JSBody(params = {"ac", "data"}, script = "var b=ac.createBuffer(1,data.length,ac.sampleRate);b.getChannelData(0).set(data);return b;")
    public static native Buffer buffer(Ctx ac, @JSByRef float[] data);

    /** 測試用：把引擎聲的節點放到 window.__g26A（名稱與原版的 audio 物件相同），比對各車隊的聲音參數。 */
    @JSBody(params = {"o1", "o2", "o3", "g3", "sh", "f", "g", "gw", "gm", "cg"}, script = "window.__g26A={o1:o1,o2:o2,o3:o3,g3:g3,sh:sh,f:f,g:g,gw:gw,gm:gm,cg:cg}")
    public static native void expose(Osc o1, Osc o2, Osc o3, Gain g3, Shaper sh, Filter f, Gain g, Gain gw, Gain gm, Gain cg);
}

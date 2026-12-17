package com.grid2026.bridge;

import com.grid2026.track.TrackBuilder;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * 開發用的檢查入口（不是遊戲本體，網站不會載入）：編成 build/dev/grid-dev.js 後，檢查程式在瀏覽器裡呼叫
 * {@code window.G26Dev.track(id)}，拿 Java 建出的賽道資料和原版 JavaScript 的 loadTrackCore 逐項比對。
 */
public final class DevExports {
    private DevExports() {
    }

    @JSFunctor
    public interface TrackFn extends JSObject {
        JSObject call(String id);
    }

    @JSFunctor
    public interface TerrainFn extends JSObject {
        double call(double x, double z);
    }

    @JSBody(params = {"f", "g"}, script = "window.G26Dev={track:f,terrain:g};")
    private static native void expose(TrackFn f, TerrainFn g);

    @JSBody(script = "return {};")
    private static native JSObject obj();

    @JSBody(params = {"o", "k", "a"}, script = "o[k]=Array.from(a);")
    private static native void putArr(JSObject o, String k, double[] a);

    @JSBody(params = {"o", "k", "a"}, script = "o[k]=Array.from(a);")
    private static native void putInt(JSObject o, String k, int[] a);

    @JSBody(params = {"o", "k", "v"}, script = "o[k]=v;")
    private static native void put(JSObject o, String k, double v);

    private static TrackData last;

    public static void main(String[] args) {
        JsHooks.install();
        expose(id -> {
            TrackData t = TrackBuilder.build(TrackDefs.ALL[TrackDefs.indexOf(id)]);
            last = t;
            JSObject o = obj();
            put(o, "N", t.n);
            put(o, "DS", t.ds);
            put(o, "TL", t.tl);
            putArr(o, "PX", t.px); putArr(o, "PZ", t.pz); putArr(o, "PY", t.py); putArr(o, "TX", t.tx); putArr(o, "TZ", t.tz);
            putArr(o, "NX", t.nx); putArr(o, "NZ", t.nz); putArr(o, "KS", t.ks); putArr(o, "LINE", t.line); putArr(o, "HWA", t.hwa);
            putArr(o, "NRE", t.nre); putArr(o, "NRG", t.nrg); putInt(o, "NRW", t.nrw); putArr(o, "BK", t.bk); putInt(o, "BKSTEEP", t.bksteep);
            putInt(o, "XN", t.xn); putInt(o, "BR", t.br); putArr(o, "WL", t.wl); putArr(o, "WR", t.wr); putArr(o, "GR", t.gr); putArr(o, "VK", t.vk);
            putArr(o, "TGL", t.tgl); putArr(o, "TGR", t.tgr); putInt(o, "HUBKL", t.hubkl); putInt(o, "HUBKR", t.hubkr);
            putArr(o, "TSX", t.tsx); putArr(o, "TSZ", t.tsz); putArr(o, "TSY", t.tsy);
            putArr(o, "BB", t.bb); put(o, "CX", t.cx); put(o, "CZ", t.cz); put(o, "RAD", t.rad); put(o, "HAVG", t.havg); put(o, "HRANGE", t.hrange);
            put(o, "TCELL", t.tcell); put(o, "TR0", t.tr0); put(o, "OTDET", t.otdet); putArr(o, "SECT", t.sect);
            putArr(o, "zoneA", t.zoneA); putArr(o, "zoneB", t.zoneB); putArr(o, "zoneDet", t.zoneDet); putArr(o, "zoneLen", t.zoneLen);
            double[] pit = {t.pitSide, t.pitA, t.pitLen, t.pitT, t.pitPW, t.pitL0, t.pitL1, t.pitFront, t.pitDep, t.pitMid, t.pitRoom[0], t.pitRoom[1]};
            putArr(o, "PIT", pit);
            putArr(o, "pitBoxes", t.pitBoxes);
            put(o, "pitAdef", t.def.pitA);
            int nh = t.hubs.length;
            put(o, "nHubs", nh);
            for (int h = 0; h < nh; h++) {
                TrackData.Hub u = t.hubs[h];
                putArr(o, "hub" + h, new double[]{u.x, u.hy, u.z, u.sd, u.i0, u.len, u.onN ? 1 : 0, u.r, u.ym, u.a0, u.dir});
                putArr(o, "hubY" + h, u.y); putArr(o, "hubP" + h, u.p); putArr(o, "hubDH" + h, u.dh); putArr(o, "hubRO" + h, u.ro);
                putArr(o, "hubRo2" + h, u.rO); putArr(o, "hubA" + h, u.a); putInt(o, "hubRows" + h, u.rows);
            }
            return o;
        }, (x, z) -> last.terrainH(x, z));
    }
}

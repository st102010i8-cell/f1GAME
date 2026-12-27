package com.grid2026.bridge;

import org.teavm.jso.JSBody;

/**
 * 開車時不讓螢幕自動變暗、鎖定（4.0.0-alpha.78）：用手把玩手機或平板時手指不碰螢幕，系統會以為沒有人在用。
 *
 * <p>用瀏覽器的 Screen Wake Lock（沒有這個功能的瀏覽器照舊）。切到背景時系統會自己收回，回來後再要一次；
 * 被拒絕（例如省電模式）時每 10 秒再試一次。選單與暫停時放開，不多耗電。
 */
public final class WakeLock {
    private WakeLock() {
    }

    private static boolean want;
    private static double next;

    /** 每格：現在要不要保持螢幕亮著。 */
    public static void tick(double now, boolean on) {
        if (on == want && (!on || now < next)) return;
        want = on;
        next = now + 10000;
        if (on) hold();
        else release();
    }

    /** 已經拿著或正在等回應時不重複要；等到時已經不需要了就馬上放開。 */
    @JSBody(params = {}, script = "try{var w=window.__g26wl||(window.__g26wl={});w.on=true;if(!navigator.wakeLock||w.busy||(w.lock&&!w.lock.released)||document.visibilityState!=='visible')return;"
            + "w.busy=true;navigator.wakeLock.request('screen').then(function(l){w.busy=false;w.lock=l;if(!w.on)l.release().catch(function(){})},function(){w.busy=false})}catch(e){}")
    private static native void hold();

    @JSBody(params = {}, script = "try{var w=window.__g26wl;if(!w)return;w.on=false;if(w.lock&&!w.lock.released)w.lock.release().catch(function(){})}catch(e){}")
    private static native void release();
}

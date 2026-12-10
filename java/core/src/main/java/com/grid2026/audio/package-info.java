/**
 * 音效（引擎聲、輪胎聲、撞擊、觀眾、無線電提示音）。
 *
 * <p>第 1 階段沒有聲音。原版 js/audio.js 用 Web Audio 即時合成引擎聲；Java 版之後會用 libGDX 的
 * AudioDevice（桌面）／網頁後端的音訊 API 實作，注意 iPhone Safari 必須在使用者第一次觸控後才能開始播放。</p>
 */
package com.grid2026.audio;

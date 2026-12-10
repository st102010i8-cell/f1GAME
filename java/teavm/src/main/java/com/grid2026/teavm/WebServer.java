package com.grid2026.teavm;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;

/**
 * 本機測試用的小型網頁伺服器（只在電腦上執行，不會進到網頁裡）。
 * ./gradlew teavm:run 會先建置網頁版，再用它在 http://localhost:8080/ 提供 build/dist/webapp。
 *
 * <p>直接用瀏覽器開 index.html（file://）不行：瀏覽器禁止從本機檔案用 XHR 載入 app.js 與資源，
 * 所以需要一個伺服器。同一個網路的手機也可以連 http://電腦IP:8080/ 測觸控。</p>
 */
public class WebServer {
    public static void main(String[] args) throws IOException {
        File root = new File(args.length > 0 ? args[0] : "build/dist/webapp").getCanonicalFile();
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", ex -> serve(ex, root));
        server.start();
        System.out.println("Grid 2026 網頁版：http://localhost:" + port + "/   （Ctrl+C 結束）");
    }

    private static void serve(HttpExchange ex, File root) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.endsWith("/")) path += "index.html";
        File f = new File(root, path).getCanonicalFile();
        if (!f.getPath().startsWith(root.getPath()) || !f.isFile()) {
            byte[] msg = "404".getBytes();
            ex.sendResponseHeaders(404, msg.length);
            try (OutputStream o = ex.getResponseBody()) { o.write(msg); }
            return;
        }
        String n = f.getName();
        String type = n.endsWith(".html") ? "text/html; charset=utf-8"
                : n.endsWith(".js") ? "text/javascript" : n.endsWith(".png") ? "image/png"
                : n.endsWith(".wasm") ? "application/wasm" : n.endsWith(".txt") || n.endsWith(".glsl") || n.endsWith(".fnt") ? "text/plain"
                : "application/octet-stream";
        byte[] data = Files.readAllBytes(f.toPath());
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(data); }
    }
}

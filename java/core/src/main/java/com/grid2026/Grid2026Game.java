package com.grid2026;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.grid2026.car.Car;
import com.grid2026.car.CarModelFactory;
import com.grid2026.car.CarView;
import com.grid2026.race.ChaseCamera;
import com.grid2026.race.RaceWorld;
import com.grid2026.race.TrackScene;
import com.grid2026.track.RedBullRingData;
import com.grid2026.track.Track;
import com.grid2026.track.TrackMeshBuilder;
import com.grid2026.track.TrackTextures;
import com.grid2026.ui.Hud;
import com.grid2026.ui.InputState;
import com.grid2026.ui.LoadingView;
import com.grid2026.util.GameShader;
import com.grid2026.util.PlatformBridge;

/**
 * 遊戲主程式（libGDX 的 ApplicationListener），桌面版與網頁版共用。
 *
 * <p>流程：</p>
 * <ol>
 *   <li>載入：每畫一格只做一個步驟（產生貼圖 → 賽道運算 → 產生網格 → 建車），
 *       中間可以更新進度條；網頁版透過 {@link PlatformBridge} 把進度交給 HTML 載入畫面。</li>
 *   <li>駕駛：{@link RaceWorld} 跑固定步長物理，畫面用插值後的車身位置畫賽道、車子、HUD 與觸控按鈕。</li>
 * </ol>
 * <p>視窗大小改變（含手機轉成橫向）時 {@link #resize} 重新設定鏡頭與版面。</p>
 */
public class Grid2026Game extends ApplicationAdapter {
    private final PlatformBridge bridge;

    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private final Matrix4 ortho = new Matrix4();
    private LoadingView loadingView;

    // 載入中
    private int loadStep;
    private Track track;
    private TrackTextures textures;
    private TrackScene scene;

    // 駕駛中
    private boolean ready;
    private boolean doneReported;
    private RaceWorld world;
    private ModelBatch modelBatch;
    private ChaseCamera chase;
    private Model carModel;
    private CarView carView;
    private final Car.Pose pose = new Car.Pose();
    private final InputState input = new InputState();
    private Hud hud;

    private int width = 1, height = 1;

    public Grid2026Game(PlatformBridge bridge) {
        this.bridge = bridge == null ? PlatformBridge.NONE : bridge;
    }

    public Grid2026Game() {
        this(PlatformBridge.NONE);
    }

    /** 載入步驟總數：貼圖 3 + 賽道 5 + 網格 6 + 完成 1。 */
    private static final int TOTAL_STEPS = TrackTextures.STEPS + Track.BUILD_STEPS + TrackMeshBuilder.BUILD_STEPS + 1;

    @Override
    public void create() {
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        loadingView = new LoadingView();
        hud = new Hud();
        input.touch.visible = bridge.isTouchDevice();
        track = new Track(RedBullRingData.def());
        scene = new TrackScene(track);
        textures = scene.textures;
        resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        bridge.loadingProgress(0, "準備中");
    }

    /** 做一個載入步驟，回傳下一步的說明。 */
    private String loadOne(int k) {
        int a = TrackTextures.STEPS, b = a + Track.BUILD_STEPS, c = b + TrackMeshBuilder.BUILD_STEPS;
        if (k < a) {
            textures.buildStep(k);
        } else if (k < b) {
            track.buildStep(k - a);
        } else if (k < c) {
            scene.builder.buildStep(k - b);
        } else {
            scene.finish();
            modelBatch = new ModelBatch(new GameShader.Provider(scene.lighting));
            chase = new ChaseCamera(width, height);
            carModel = CarModelFactory.build();
            carView = new CarView(carModel);
            world = new RaceWorld(track, input);
            ready = true;
        }
        int n = k + 1;
        if (n < a) return "產生貼圖";
        if (n < b) return Track.stepName(n - a);
        if (n < c) return TrackMeshBuilder.stepName(n - b);
        return "準備賽車";
    }

    @Override
    public void resize(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        ortho.setToOrtho2D(0, 0, width, height);
        shapes.setProjectionMatrix(ortho);
        batch.setProjectionMatrix(ortho);
        hud.layout(width, height);
        input.touch.layout(width, height);
        hud.setTouchGap(input.touch.steerRightEdge(), input.touch.pedalLeftEdge());
        if (chase != null) chase.resize(width, height);
    }

    @Override
    public void render() {
        // 每格確認一次實際畫布大小（網頁版轉向、全螢幕切換時，事件可能比畫布慢一步）
        int bw = Gdx.graphics.getBackBufferWidth(), bh = Gdx.graphics.getBackBufferHeight();
        if (bw != width || bh != height) resize(bw, bh);
        Gdx.gl.glViewport(0, 0, width, height);

        if (!ready) {
            long t0 = System.currentTimeMillis();
            String next = loadOne(loadStep++);
            Gdx.app.log("Grid2026", "load step " + loadStep + "/" + TOTAL_STEPS + " " + (System.currentTimeMillis() - t0) + " ms");
            float p = Math.min(1f, loadStep / (float) TOTAL_STEPS);
            bridge.loadingProgress(p, next);
            Gdx.gl.glClearColor(0.043f, 0.055f, 0.075f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            loadingView.draw(shapes, batch, width, height, p);
            return;
        }

        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.25f);
        world.update(dt);
        if (world.justReset) {
            world.justReset = false;
            chase.snap();
        }
        Car car = world.player;
        car.lerpTo(world.alpha, pose);
        chase.update(pose, dt);
        carView.update(car, pose);

        float[] fog = {scene.lighting.fogColor.x, scene.lighting.fogColor.y, scene.lighting.fogColor.z};
        Gdx.gl.glClearColor(fog[0], fog[1], fog[2], 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        modelBatch.begin(chase.cam);
        if (scene.sky != null) modelBatch.render(scene.sky);
        modelBatch.render(scene.instances);
        modelBatch.render(carView.instance);
        modelBatch.end();

        // 2D：HUD 與觸控按鈕
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        hud.drawShapes(shapes, car, input.touch.visible);
        input.touch.draw(shapes);
        shapes.end();
        batch.begin();
        hud.drawText(batch, car, input.touch.visible);
        batch.end();

        if (!doneReported) {
            doneReported = true;
            bridge.loadingDone();
        }
    }

    /** 測試用：目前的車（網頁版自動測試透過它讀狀態）。 */
    public Car player() {
        return world == null ? null : world.player;
    }

    public boolean isReady() {
        return ready;
    }

    public RaceWorld world() {
        return world;
    }

    @Override
    public void dispose() {
        if (modelBatch != null) modelBatch.dispose();
        if (carModel != null) carModel.dispose();
        if (scene != null) scene.dispose();
        shapes.dispose();
        batch.dispose();
        hud.dispose();
        loadingView.dispose();
    }
}

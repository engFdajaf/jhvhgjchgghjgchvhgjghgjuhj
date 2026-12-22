package com.soursenava.filament;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.opengl.Matrix;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.animation.LinearInterpolator;

import com.google.android.filament.Camera;
import com.google.android.filament.Colors;
import com.google.android.filament.Engine;
import com.google.android.filament.Filament;
import com.google.android.filament.IndexBuffer;
import com.google.android.filament.LightManager;
import com.google.android.filament.Material;
import com.google.android.filament.MaterialInstance;
import com.google.android.filament.MathUtils;
import com.google.android.filament.Renderer;
import com.google.android.filament.RenderableManager;
import com.google.android.filament.Scene;
import com.google.android.filament.Skybox;
import com.google.android.filament.SwapChain;
import com.google.android.filament.TransformManager;
import com.google.android.filament.View;
import com.google.android.filament.Viewport;
import com.google.android.filament.VertexBuffer;
import com.google.android.filament.android.DisplayHelper;
import com.google.android.filament.android.FilamentHelper;
import com.google.android.filament.android.UiHelper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;

public class MainActivity extends Activity {
    static {
        Filament.init();
    }

    private SurfaceView surfaceView;
    private UiHelper uiHelper;
    private DisplayHelper displayHelper;
    private Engine engine;
    private Renderer renderer;
    private Scene scene;
    private View view;
    private Camera camera;
    private Material material;
    private MaterialInstance cubeMaterial;
    private MaterialInstance groundMaterial;
    private VertexBuffer vertexBuffer;
    private IndexBuffer indexBuffer;
    private int cubeEntity;
    private int groundEntity;
    private int lightEntity;
    private SwapChain swapChain;
    private Choreographer choreographer;
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (uiHelper.isReadyToRender() && swapChain != null
                    && renderer.beginFrame(swapChain, frameTimeNanos)) {
                renderer.render(view);
                renderer.endFrame();
            }
            choreographer.postFrameCallback(this);
        }
    };
    private ValueAnimator animator;
    private final float[] transformMatrix = new float[16];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        surfaceView = new SurfaceView(this);
        setContentView(surfaceView);
        displayHelper = new DisplayHelper(this);
        setupSurfaceView();
        setupFilament();
        setupView();
        setupScene();
    }

    private void setupSurfaceView() {
        uiHelper = new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK);
        uiHelper.setRenderCallback(new SurfaceCallback());
        uiHelper.attachTo(surfaceView);
    }

    private void setupFilament() {
        engine = Engine.create();
        renderer = engine.createRenderer();
        scene = engine.createScene();
        view = engine.createView();
        camera = engine.createCamera(engine.getEntityManager().create());
    }

    private void setupView() {
        scene.setSkybox(new Skybox.Builder().color(0.035f, 0.035f, 0.035f, 1.0f).build(engine));
        if (engine.getActiveFeatureLevel() == Engine.FeatureLevel.FEATURE_LEVEL_0) {
            view.setPostProcessingEnabled(false);
        }
        view.setCamera(camera);
        view.setScene(scene);
        view.setShadowingEnabled(true);
    }

    private void setupScene() {
        loadMaterial();
        createMesh();
        cubeMaterial = material.createInstance();
        cubeMaterial.setParameter("baseColor", Colors.RgbType.SRGB, 0.8f, 0.25f, 0.1f);
        cubeMaterial.setParameter("roughness", 0.25f);
        cubeMaterial.setParameter("metallic", 0.0f);
        groundMaterial = material.createInstance();
        groundMaterial.setParameter("baseColor", Colors.RgbType.SRGB, 0.25f, 0.25f, 0.25f);
        groundMaterial.setParameter("roughness", 0.8f);
        groundMaterial.setParameter("metallic", 0.0f);

        cubeEntity = createRenderable(cubeMaterial);
        groundEntity = createRenderable(groundMaterial);
        scene.addEntity(cubeEntity);
        scene.addEntity(groundEntity);

        TransformManager transformManager = engine.getTransformManager();
        Matrix.setIdentityM(transformMatrix, 0);
        Matrix.translateM(transformMatrix, 0, 0, -1.1f, 0);
        Matrix.scaleM(transformMatrix, 0, 10.0f, 0.1f, 10.0f);
        transformManager.setTransform(transformManager.getInstance(groundEntity), transformMatrix);
        Matrix.setIdentityM(transformMatrix, 0);
        transformManager.setTransform(transformManager.getInstance(cubeEntity), transformMatrix);

        lightEntity = engine.getEntityManager().create();
        float[] color = Colors.cct(5500.0f);
        new LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(color[0], color[1], color[2])
                .intensity(110000.0f)
                .direction(0.0f, -0.5f, -1.0f)
                .castShadows(true)
                .build(engine, lightEntity);
        scene.addEntity(lightEntity);

        camera.setExposure(16.0f, 1.0f / 125.0f, 100.0f);
        camera.lookAt(0.0, 3.0, 6.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0);
        startAnimation();
    }

    private int createRenderable(MaterialInstance materialInstance) {
        int entity = engine.getEntityManager().create();
        new RenderableManager.Builder(1)
                .boundingBox(new com.google.android.filament.Box(0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES,
                        vertexBuffer, indexBuffer, 0, 36)
                .material(0, materialInstance)
                .castShadows(true)
                .receiveShadows(true)
                .build(engine, entity);
        return entity;
    }

    private void loadMaterial() {
        ByteBuffer payload = readUncompressedAsset("materials/lit.filamat");
        material = new Material.Builder().payload(payload, payload.remaining()).build(engine);
    }

    private void createMesh() {
        final int vertexSize = 7 * 4;
        float[] tfPX = new float[4];
        float[] tfNX = new float[4];
        float[] tfPY = new float[4];
        float[] tfNY = new float[4];
        float[] tfPZ = new float[4];
        float[] tfNZ = new float[4];
        MathUtils.packTangentFrame(0, 1, 0, 0, 0, -1, 1, 0, 0, tfPX);
        MathUtils.packTangentFrame(0, 1, 0, 0, 0, -1, -1, 0, 0, tfNX);
        MathUtils.packTangentFrame(-1, 0, 0, 0, 0, -1, 0, 1, 0, tfPY);
        MathUtils.packTangentFrame(-1, 0, 0, 0, 0, -1, 0, -1, 0, tfNY);
        MathUtils.packTangentFrame(0, 1, 0, 1, 0, 0, 0, 0, 1, tfPZ);
        MathUtils.packTangentFrame(0, -1, 0, 1, 0, 0, 0, 0, -1, tfNZ);

        ByteBuffer vertexData = ByteBuffer.allocate(24 * vertexSize).order(ByteOrder.nativeOrder());
        putVertex(vertexData, -1, -1, -1, tfNZ);
        putVertex(vertexData, -1, 1, -1, tfNZ);
        putVertex(vertexData, 1, 1, -1, tfNZ);
        putVertex(vertexData, 1, -1, -1, tfNZ);
        putVertex(vertexData, 1, -1, -1, tfPX);
        putVertex(vertexData, 1, -1, 1, tfPX);
        putVertex(vertexData, 1, 1, 1, tfPX);
        putVertex(vertexData, 1, 1, -1, tfPX);
        putVertex(vertexData, -1, -1, 1, tfPZ);
        putVertex(vertexData, -1, 1, 1, tfPZ);
        putVertex(vertexData, 1, 1, 1, tfPZ);
        putVertex(vertexData, 1, -1, 1, tfPZ);
        putVertex(vertexData, -1, -1, -1, tfNX);
        putVertex(vertexData, -1, -1, 1, tfNX);
        putVertex(vertexData, -1, 1, 1, tfNX);
        putVertex(vertexData, -1, 1, -1, tfNX);
        putVertex(vertexData, -1, -1, 1, tfNY);
        putVertex(vertexData, -1, -1, -1, tfNY);
        putVertex(vertexData, 1, -1, -1, tfNY);
        putVertex(vertexData, 1, -1, 1, tfNY);
        putVertex(vertexData, -1, 1, -1, tfPY);
        putVertex(vertexData, -1, 1, 1, tfPY);
        putVertex(vertexData, 1, 1, 1, tfPY);
        putVertex(vertexData, 1, 1, -1, tfPY);
        vertexData.flip();

        vertexBuffer = new VertexBuffer.Builder()
                .bufferCount(1)
                .vertexCount(24)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0,
                        VertexBuffer.AttributeType.FLOAT3, 0, vertexSize)
                .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0,
                        VertexBuffer.AttributeType.FLOAT4, 3 * 4, vertexSize)
                .build(engine);
        vertexBuffer.setBufferAt(engine, 0, vertexData);

        ByteBuffer indexData = ByteBuffer.allocate(36 * 2).order(ByteOrder.nativeOrder());
        for (int face = 0; face < 6; face++) {
            short i = (short) (face * 4);
            indexData.putShort(i);
            indexData.putShort((short) (i + 1));
            indexData.putShort((short) (i + 2));
            indexData.putShort(i);
            indexData.putShort((short) (i + 2));
            indexData.putShort((short) (i + 3));
        }
        indexData.flip();
        indexBuffer = new IndexBuffer.Builder()
                .indexCount(36)
                .bufferType(IndexBuffer.Builder.IndexType.USHORT)
                .build(engine);
        indexBuffer.setBuffer(engine, indexData);
    }

    private void putVertex(ByteBuffer buffer, float x, float y, float z, float[] tangents) {
        buffer.putFloat(x);
        buffer.putFloat(y);
        buffer.putFloat(z);
        for (float tangent : tangents) {
            buffer.putFloat(tangent);
        }
    }

    private void startAnimation() {
        animator = ValueAnimator.ofFloat(0.0f, 360.0f);
        animator.setDuration(6000);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            float angle = (Float) animation.getAnimatedValue();
            Matrix.setRotateM(transformMatrix, 0, angle, 0.0f, 1.0f, 0.0f);
            TransformManager transformManager = engine.getTransformManager();
            transformManager.setTransform(transformManager.getInstance(cubeEntity), transformMatrix);
        });
        animator.start();
    }

    private ByteBuffer readUncompressedAsset(String assetName) {
        try (AssetFileDescriptor descriptor = getAssets().openFd(assetName)) {
            InputStream input = descriptor.createInputStream();
            ByteBuffer destination = ByteBuffer.allocate((int) descriptor.getLength());
            ReadableByteChannel source = Channels.newChannel(input);
            source.read(destination);
            source.close();
            destination.rewind();
            return destination;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        choreographer = Choreographer.getInstance();
        choreographer.postFrameCallback(frameCallback);
        if (animator != null) {
            animator.start();
        }
    }

    @Override
    protected void onPause() {
        if (choreographer != null) {
            choreographer.removeFrameCallback(frameCallback);
        }
        if (animator != null) {
            animator.cancel();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (choreographer != null) {
            choreographer.removeFrameCallback(frameCallback);
        }
        if (animator != null) {
            animator.cancel();
        }
        uiHelper.detach();
        engine.destroyEntity(lightEntity);
        engine.destroyEntity(cubeEntity);
        engine.destroyEntity(groundEntity);
        engine.destroyRenderer(renderer);
        engine.destroyVertexBuffer(vertexBuffer);
        engine.destroyIndexBuffer(indexBuffer);
        engine.destroyMaterialInstance(cubeMaterial);
        engine.destroyMaterialInstance(groundMaterial);
        engine.destroyMaterial(material);
        engine.destroyView(view);
        engine.destroyScene(scene);
        engine.destroyCameraComponent(camera.getEntity());
        engine.getEntityManager().destroy(lightEntity);
        engine.getEntityManager().destroy(cubeEntity);
        engine.getEntityManager().destroy(groundEntity);
        engine.getEntityManager().destroy(camera.getEntity());
        engine.destroy();
        super.onDestroy();
    }

    private class SurfaceCallback implements UiHelper.RendererCallback {
        @Override
        public void onNativeWindowChanged(Surface surface) {
            if (swapChain != null) {
                engine.destroySwapChain(swapChain);
            }
            swapChain = engine.createSwapChain(surface);
            displayHelper.attach(renderer, surfaceView.getDisplay());
        }

        @Override
        public void onDetachedFromSurface() {
            displayHelper.detach();
            if (swapChain != null) {
                engine.destroySwapChain(swapChain);
                engine.flushAndWait();
                swapChain = null;
            }
        }

        @Override
        public void onResized(int width, int height) {
            double aspect = (double) width / height;
            camera.setProjection(45.0, aspect, 0.1, 100.0, Camera.Fov.VERTICAL);
            view.setViewport(new Viewport(0, 0, width, height));
            FilamentHelper.synchronizePendingFrames(engine);
        }
    }
}

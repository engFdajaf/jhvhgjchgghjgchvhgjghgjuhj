package com.soursenava.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.util.Log;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GameRenderer implements GLSurfaceView.Renderer {
    public interface GameEventListener {
        void onShot(int weaponIndex);
        void onReload();
        void onPlayerHit();
        void onEnemyKilled();
        void onImpact();
    }

    private enum EnemyState {
        PATROL, CHASE, ATTACK, DEAD
    }

    private static class Enemy {
        float x;
        float z;
        float yaw;
        float hp = 100;
        float shootCd;
        float moveAmount;
        float animationPhase;
        float patrolX;
        float patrolZ;
        EnemyState state = EnemyState.PATROL;

        Enemy(float x, float z) {
            this.x = x;
            this.z = z;
        }
    }

    private static class Bullet {
        float x;
        float y;
        float z;
        float dx;
        float dy;
        float dz;
        float speed;
        float damage;
        float life = 3.0f;
        boolean fromPlayer;

        Bullet(float x, float y, float z, float dx, float dy, float dz,
               float speed, float damage, boolean fromPlayer) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.speed = speed;
            this.damage = damage;
            this.fromPlayer = fromPlayer;
        }
    }

    private static class Particle {
        float x;
        float y;
        float z;
        float vx;
        float vy;
        float vz;
        float life;
        float r;
        float g;
        float b;

        Particle(float x, float y, float z, float vx, float vy, float vz,
                 float life, float r, float g, float b) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.life = life;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private static class Obstacle {
        float x;
        float z;
        float yOffset;
        float w;
        float h;
        float d;
        float r;
        float g;
        float b;
        float pattern;
        boolean solid;

        Obstacle(float x, float z, float w, float h, float d, float r, float g, float b) {
            this(x, z, 0, w, h, d, r, g, b, 2.0f, true);
        }

        Obstacle(float x, float z, float yOffset, float w, float h, float d,
                 float r, float g, float b, float pattern, boolean solid) {
            this.x = x;
            this.z = z;
            this.yOffset = yOffset;
            this.w = w;
            this.h = h;
            this.d = d;
            this.r = r;
            this.g = g;
            this.b = b;
            this.pattern = pattern;
            this.solid = solid;
        }
    }

    private static final String TAG = "ShadowStrike";
    private static final int TERRAIN_N = 48;
    private static final float TERRAIN_SCALE = 80.0f;
    private static final float EXTRACTION_X = 0.0f;
    private static final float EXTRACTION_Z = -32.0f;
    private static final String[] WEAPON_NAMES = {"RIFLE", "PISTOL", "SNIPER"};
    private static final int[] MAGAZINE_SIZE = {30, 12, 5};
    private static final int[] START_RESERVE = {120, 48, 20};
    private static final int[] WEAPON_DAMAGE = {34, 50, 100};
    private static final float[] FIRE_INTERVAL = {0.12f, 0.35f, 1.0f};
    private static final float[] RELOAD_TIME = {1.8f, 1.4f, 2.4f};
    private static final float[] BULLET_SPEED = {45.0f, 35.0f, 70.0f};

    private final Object gameLock = new Object();
    private final Random random = new Random();
    private final Context context;
    private final float[] projectionMatrix = new float[16];
    private final float[] viewMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];
    private final float[] parentMatrix = new float[16];
    private final float[] localMatrix = new float[16];

    private Mesh terrainMesh;
    private Mesh cubeMesh;
    private Mesh sphereMesh;
    private final List<Obstacle> obstacles = new ArrayList<>();
    private List<Enemy> enemies = new ArrayList<>();
    private List<Bullet> bullets = new ArrayList<>();
    private List<Particle> particles = new ArrayList<>();

    private int program;
    private int positionHandle;
    private int normalHandle;
    private int colorHandle;
    private int mvpHandle;
    private int modelHandle;
    private int viewPosHandle;
    private int lightDirHandle;
    private int fogColorHandle;
    private int fogNearHandle;
    private int fogFarHandle;
    private int patternHandle;
    private int textureHandle;
    private int hasTextureHandle;
    private int concreteTexture;

    private float camYaw;
    private float camPitch = 0.12f;
    private float playerYaw;
    private float playerX;
    private float playerZ;
    private float jumpOffset;
    private float verticalVelocity;
    private boolean onGround = true;
    private boolean firstPerson;
    private boolean aiming;
    private boolean crouching;
    private boolean running;
    private boolean firing;
    private boolean paused;
    private float moveForward;
    private float moveStrafe;
    private float playerMoveAmount;
    private float playerVelX;
    private float playerVelZ;
    private float animationPhase;
    private float landingDip;
    private float sensitivity = 1.0f;
    private float recoil;
    private float currentFov = 60.0f;
    private float smoothCamX;
    private float smoothCamY;
    private float smoothCamZ;
    private float smoothTargetX;
    private float smoothTargetY;
    private float smoothTargetZ;
    private boolean cameraInitialized;

    private int playerHP = 100;
    private int kills;
    private boolean gameOver;
    private boolean victory;
    private int currentWeapon;
    private int[] ammo = new int[WEAPON_NAMES.length];
    private int[] reserve = new int[WEAPON_NAMES.length];
    private float fireCooldown;
    private float reloadTimer;
    private boolean reloading;

    private float time;
    private long lastFrameTime;
    private float fps;
    private int screenWidth = 1;
    private int screenHeight = 1;
    private GameEventListener eventListener;

    public GameRenderer(Context context) {
        this.context = context.getApplicationContext();
        cubeMesh = Mesh.createCube();
        sphereMesh = Mesh.createSphere(6, 12);
        terrainMesh = createTerrainMesh();
        initObstacles();
        restart();
    }

    public void setEventListener(GameEventListener listener) {
        synchronized (gameLock) {
            eventListener = listener;
        }
    }

    public void setMoveInput(float forward, float strafe) {
        synchronized (gameLock) {
            float magnitude = (float) Math.sqrt(forward * forward + strafe * strafe);
            if (magnitude > 1.0f) {
                forward /= magnitude;
                strafe /= magnitude;
            }
            moveForward = forward;
            moveStrafe = strafe;
        }
    }

    public void look(float dx, float dy) {
        synchronized (gameLock) {
            float factor = 0.005f * sensitivity;
            camYaw -= dx * factor;
            camPitch -= dy * factor;
            camPitch = clamp(camPitch, -1.1f, 1.1f);
        }
    }

    public void setSensitivity(float sensitivity) {
        synchronized (gameLock) {
            this.sensitivity = clamp(sensitivity, 0.2f, 3.0f);
        }
    }

    public void setAiming(boolean aiming) {
        synchronized (gameLock) {
            this.aiming = aiming;
        }
    }

    public void setFiring(boolean firing) {
        synchronized (gameLock) {
            this.firing = firing;
        }
    }

    public void setCrouching(boolean crouching) {
        synchronized (gameLock) {
            this.crouching = crouching;
        }
    }

    public void setRunning(boolean running) {
        synchronized (gameLock) {
            this.running = running;
        }
    }

    public void setPaused(boolean paused) {
        synchronized (gameLock) {
            this.paused = paused;
            firing = false;
            moveForward = 0;
            moveStrafe = 0;
            playerMoveAmount = 0;
            playerVelX = 0;
            playerVelZ = 0;
            aiming = false;
            crouching = false;
            running = false;
            lastFrameTime = 0;
        }
    }

    public void toggleView() {
        synchronized (gameLock) {
            firstPerson = !firstPerson;
        }
    }

    public void jump() {
        synchronized (gameLock) {
            if (onGround && !paused && !gameOver && !victory) {
                verticalVelocity = 6.0f;
                onGround = false;
            }
        }
    }

    public void shoot() {
        synchronized (gameLock) {
            tryShoot();
        }
    }

    public void reload() {
        synchronized (gameLock) {
            startReload();
        }
    }

    public void switchWeapon() {
        synchronized (gameLock) {
            currentWeapon = (currentWeapon + 1) % WEAPON_NAMES.length;
            reloading = false;
            reloadTimer = 0;
            fireCooldown = 0.25f;
        }
    }

    public void restart() {
        synchronized (gameLock) {
            playerHP = 100;
            kills = 0;
            gameOver = false;
            victory = false;
            playerX = 0;
            playerZ = 28;
            playerYaw = 0;
            jumpOffset = 0;
            verticalVelocity = 0;
            onGround = true;
            camYaw = 0;
            camPitch = 0.12f;
            recoil = 0;
            firstPerson = false;
            aiming = false;
            crouching = false;
            running = false;
            firing = false;
            moveForward = 0;
            moveStrafe = 0;
            playerMoveAmount = 0;
            playerVelX = 0;
            playerVelZ = 0;
            animationPhase = 0;
            landingDip = 0;
            currentFov = 60.0f;
            cameraInitialized = false;
            currentWeapon = 0;
            ammo = new int[WEAPON_NAMES.length];
            reserve = new int[WEAPON_NAMES.length];
            for (int i = 0; i < WEAPON_NAMES.length; i++) {
                ammo[i] = MAGAZINE_SIZE[i];
                reserve[i] = START_RESERVE[i];
            }
            fireCooldown = 0;
            reloadTimer = 0;
            reloading = false;
            bullets = new ArrayList<>();
            particles = new ArrayList<>();
            enemies = new ArrayList<>();
            initEnemies();
            time = 0;
            lastFrameTime = 0;
        }
    }

    public int getPlayerHP() {
        synchronized (gameLock) {
            return playerHP;
        }
    }

    public int getKills() {
        synchronized (gameLock) {
            return kills;
        }
    }

    public int getEnemiesAlive() {
        synchronized (gameLock) {
            int count = 0;
            for (Enemy enemy : enemies) {
                if (enemy.state != EnemyState.DEAD) {
                    count++;
                }
            }
            return count;
        }
    }

    public int getAmmo() {
        synchronized (gameLock) {
            return ammo[currentWeapon];
        }
    }

    public int getReserveAmmo() {
        synchronized (gameLock) {
            return reserve[currentWeapon];
        }
    }

    public String getWeaponName() {
        synchronized (gameLock) {
            return WEAPON_NAMES[currentWeapon];
        }
    }

    public boolean isReloading() {
        synchronized (gameLock) {
            return reloading;
        }
    }

    public boolean isPaused() {
        synchronized (gameLock) {
            return paused;
        }
    }

    public boolean isGameOver() {
        synchronized (gameLock) {
            return gameOver;
        }
    }

    public boolean isVictory() {
        synchronized (gameLock) {
            return victory;
        }
    }

    public boolean isMissionEnded() {
        synchronized (gameLock) {
            return gameOver || victory;
        }
    }

    public int getFps() {
        synchronized (gameLock) {
            return Math.round(fps);
        }
    }

    public String getObjective() {
        synchronized (gameLock) {
            if (victory) {
                return "MISSION COMPLETE";
            }
            if (gameOver) {
                return "GAME OVER";
            }
            int remaining = getEnemiesAlive();
            if (remaining > 0) {
                return "ELIMINATE ENEMIES: " + remaining;
            }
            return "REACH EXTRACTION";
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.53f, 0.72f, 0.86f, 1.0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        String vertexShader =
                "uniform mat4 uMVPMatrix;\n" +
                "uniform mat4 uModelMatrix;\n" +
                "attribute vec3 aPosition;\n" +
                "attribute vec3 aNormal;\n" +
                "attribute vec3 aColor;\n" +
                "varying vec3 vNormal;\n" +
                "varying vec3 vWorldPos;\n" +
                "varying vec3 vColor;\n" +
                "void main() {\n" +
                "  gl_Position = uMVPMatrix * vec4(aPosition, 1.0);\n" +
                "  vNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);\n" +
                "  vWorldPos = (uModelMatrix * vec4(aPosition, 1.0)).xyz;\n" +
                "  vColor = aColor;\n" +
                "}\n";

        String fragmentShader =
                "precision mediump float;\n" +
                "varying vec3 vNormal;\n" +
                "varying vec3 vWorldPos;\n" +
                "varying vec3 vColor;\n" +
                "uniform vec3 uViewPos;\n" +
                "uniform vec3 uLightDir;\n" +
                "uniform vec3 uFogColor;\n" +
                "uniform float uFogNear;\n" +
                "uniform float uFogFar;\n" +
                "uniform float uPattern;\n" +
                "uniform sampler2D uTexture;\n" +
                "uniform float uHasTexture;\n" +
                "void main() {\n" +
                "  vec3 N = normalize(vNormal);\n" +
                "  vec3 L = normalize(uLightDir);\n" +
                "  float diff = max(dot(N, L), 0.0);\n" +
                "  vec3 baseColor = vColor;\n" +
                "  if (uPattern > 1.5 && uHasTexture > 0.5) {\n" +
                "    vec3 blend = abs(N);\n" +
                "    blend /= (blend.x + blend.y + blend.z);\n" +
                "    vec3 tx = texture2D(uTexture, vWorldPos.zy * 0.35).rgb;\n" +
                "    vec3 ty = texture2D(uTexture, vWorldPos.xz * 0.35).rgb;\n" +
                "    vec3 tz = texture2D(uTexture, vWorldPos.xy * 0.35).rgb;\n" +
                "    vec3 texColor = tx * blend.x + ty * blend.y + tz * blend.z;\n" +
                "    baseColor = texColor * (0.55 + vColor * 0.9);\n" +
                "  } else if (uPattern > 0.5) {\n" +
                "    vec3 cell = floor(vWorldPos.xyz * (uPattern > 1.5 ? 3.2 : 1.7));\n" +
                "    float noise = fract(sin(dot(cell, vec3(12.9898, 78.233, 37.719))) * 43758.5453);\n" +
                "    baseColor *= 0.78 + noise * 0.42;\n" +
                "    if (uPattern > 1.5) {\n" +
                "      float stain = fract(sin(dot(floor(vWorldPos.xyz * 1.3), vec3(4.1, 7.3, 9.2))) * 18.0);\n" +
                "      baseColor *= 0.92 + stain * 0.16;\n" +
                "    }\n" +
                "  }\n" +
                "  vec3 color = baseColor * (vec3(0.38) + diff * vec3(1.0, 0.96, 0.86));\n" +
                "  float dist = length(uViewPos - vWorldPos);\n" +
                "  float fogFactor = clamp((dist - uFogNear) / (uFogFar - uFogNear), 0.0, 1.0);\n" +
                "  color = mix(color, uFogColor, fogFactor);\n" +
                "  gl_FragColor = vec4(color, 1.0);\n" +
                "}\n";

        int vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexShader);
        int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShader);
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vertex);
        GLES20.glAttachShader(program, fragment);
        GLES20.glLinkProgram(program);
        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new RuntimeException("Shader link failed: " + log);
        }

        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        normalHandle = GLES20.glGetAttribLocation(program, "aNormal");
        colorHandle = GLES20.glGetAttribLocation(program, "aColor");
        mvpHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix");
        modelHandle = GLES20.glGetUniformLocation(program, "uModelMatrix");
        viewPosHandle = GLES20.glGetUniformLocation(program, "uViewPos");
        lightDirHandle = GLES20.glGetUniformLocation(program, "uLightDir");
        fogColorHandle = GLES20.glGetUniformLocation(program, "uFogColor");
        fogNearHandle = GLES20.glGetUniformLocation(program, "uFogNear");
        fogFarHandle = GLES20.glGetUniformLocation(program, "uFogFar");
        patternHandle = GLES20.glGetUniformLocation(program, "uPattern");
        textureHandle = GLES20.glGetUniformLocation(program, "uTexture");
        hasTextureHandle = GLES20.glGetUniformLocation(program, "uHasTexture");

        GLES20.glUseProgram(program);
        concreteTexture = loadTexture(R.raw.concrete_wall);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, concreteTexture);
        GLES20.glUniform1i(textureHandle, 0);
        GLES20.glUniform1f(hasTextureHandle, concreteTexture != 0 ? 1.0f : 0.0f);
        GLES20.glUniform3f(lightDirHandle, 0.45f, 0.8f, 0.35f);
        GLES20.glUniform3f(fogColorHandle, 0.53f, 0.72f, 0.86f);
        GLES20.glUniform1f(fogNearHandle, 28.0f);
        GLES20.glUniform1f(fogFarHandle, 85.0f);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        screenWidth = Math.max(1, width);
        screenHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, screenWidth, screenHeight);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        synchronized (gameLock) {
            float dt = lastFrameTime == 0 ? 1.0f / 60.0f : (now - lastFrameTime) / 1000000000.0f;
            lastFrameTime = now;
            dt = clamp(dt, 0.001f, 0.05f);
            float instantFps = 1.0f / dt;
            fps = fps == 0 ? instantFps : fps * 0.9f + instantFps * 0.1f;
            if (!paused && !gameOver && !victory) {
                updateGame(dt);
            }
            drawScene(dt);
        }
    }

    private void updateGame(float dt) {
        time += dt;
        fireCooldown = Math.max(0, fireCooldown - dt);
        recoil = Math.max(0, recoil - dt * 0.35f);
        if (reloading) {
            reloadTimer -= dt;
            if (reloadTimer <= 0) {
                int needed = MAGAZINE_SIZE[currentWeapon] - ammo[currentWeapon];
                int loaded = Math.min(needed, reserve[currentWeapon]);
                ammo[currentWeapon] += loaded;
                reserve[currentWeapon] -= loaded;
                reloading = false;
            }
        }
        if (firing) {
            tryShoot();
        }
        updatePlayer(dt);
        updateEnemies(dt);
        updateBullets(dt);
        updateParticles(dt);
        if (playerHP <= 0) {
            playerHP = 0;
            gameOver = true;
        }
        if (!gameOver && getEnemiesAlive() == 0) {
            float dx = playerX - EXTRACTION_X;
            float dz = playerZ - EXTRACTION_Z;
            if (dx * dx + dz * dz < 9.0f) {
                victory = true;
            }
        }
    }

    private void updatePlayer(float dt) {
        float input = (float) Math.sqrt(moveForward * moveForward + moveStrafe * moveStrafe);
        float speed = crouching ? 2.5f : running ? 8.0f : 5.0f;
        if (aiming) {
            speed *= 0.65f;
        }
        float targetVelX = 0;
        float targetVelZ = 0;
        if (input > 0.01f) {
            float forwardX = (float) -Math.sin(camYaw);
            float forwardZ = (float) -Math.cos(camYaw);
            float rightX = (float) Math.cos(camYaw);
            float rightZ = (float) -Math.sin(camYaw);
            targetVelX = (forwardX * moveForward + rightX * moveStrafe) * speed;
            targetVelZ = (forwardZ * moveForward + rightZ * moveStrafe) * speed;
            playerYaw = camYaw;
        }
        float acceleration = input > 0.01f ? 24.0f : 18.0f;
        float maxDelta = acceleration * dt;
        float diffX = targetVelX - playerVelX;
        float diffZ = targetVelZ - playerVelZ;
        float diffLength = (float) Math.sqrt(diffX * diffX + diffZ * diffZ);
        if (diffLength > maxDelta && diffLength > 0.0001f) {
            playerVelX += diffX / diffLength * maxDelta;
            playerVelZ += diffZ / diffLength * maxDelta;
        } else {
            playerVelX = targetVelX;
            playerVelZ = targetVelZ;
        }
        float velocity = (float) Math.sqrt(playerVelX * playerVelX + playerVelZ * playerVelZ);
        playerMoveAmount = clamp(velocity / 8.0f, 0.0f, 1.0f);
        if (velocity > 0.01f) {
            movePlayer(playerVelX * dt, playerVelZ * dt);
            animationPhase += velocity * dt * 2.2f;
        }
        if (!onGround) {
            verticalVelocity -= 9.8f * dt;
            jumpOffset += verticalVelocity * dt;
            if (jumpOffset <= 0) {
                landingDip = Math.min(0.16f, Math.abs(verticalVelocity) * 0.022f);
                jumpOffset = 0;
                verticalVelocity = 0;
                onGround = true;
            }
        }
        landingDip = Math.max(0, landingDip - dt * 0.45f);
    }

    private void movePlayer(float dx, float dz) {
        float feet = getPlayerFeetY();
        float height = crouching ? 1.1f : 1.8f;
        float nextX = clamp(playerX + dx, -36, 36);
        if (!collides(nextX, playerZ, 0.35f, feet, height)) {
            playerX = nextX;
        } else {
            playerVelX = 0;
        }
        float nextZ = clamp(playerZ + dz, -36, 36);
        if (!collides(playerX, nextZ, 0.35f, feet, height)) {
            playerZ = nextZ;
        } else {
            playerVelZ = 0;
        }
    }

    private void updateEnemies(float dt) {
        for (Enemy enemy : enemies) {
            if (enemy.state == EnemyState.DEAD) {
                continue;
            }
            enemy.shootCd -= dt;
            float dx = playerX - enemy.x;
            float dz = playerZ - enemy.z;
            float distance = (float) Math.sqrt(dx * dx + dz * dz);
            if (distance < 20) {
                enemy.state = distance < 12 ? EnemyState.ATTACK : EnemyState.CHASE;
            } else if (distance > 28 && enemy.state != EnemyState.PATROL) {
                enemy.state = EnemyState.PATROL;
                choosePatrolTarget(enemy);
            }

            float moveX = 0;
            float moveZ = 0;
            float speed = 0;
            if (enemy.state == EnemyState.PATROL) {
                float px = enemy.patrolX - enemy.x;
                float pz = enemy.patrolZ - enemy.z;
                if (px * px + pz * pz < 1.0f) {
                    choosePatrolTarget(enemy);
                } else {
                    moveX = px;
                    moveZ = pz;
                    speed = 1.2f;
                }
            } else if (enemy.state == EnemyState.CHASE) {
                if (distance > 8) {
                    moveX = dx;
                    moveZ = dz;
                    speed = 2.4f;
                } else {
                    enemy.state = EnemyState.ATTACK;
                }
            } else if (enemy.state == EnemyState.ATTACK) {
                if (distance > 14) {
                    enemy.state = EnemyState.CHASE;
                } else {
                    enemy.yaw = (float) Math.atan2(-dx, -dz);
                }
            }

            if (speed > 0 && (moveX != 0 || moveZ != 0)) {
                float length = (float) Math.sqrt(moveX * moveX + moveZ * moveZ);
                moveX /= length;
                moveZ /= length;
                enemy.yaw = (float) Math.atan2(-moveX, -moveZ);
                moveEnemy(enemy, moveX * speed * dt, moveZ * speed * dt);
                enemy.animationPhase += speed * dt * 2.2f;
                enemy.moveAmount = 1;
            } else {
                enemy.moveAmount = 0;
            }

            if (enemy.state == EnemyState.ATTACK && enemy.shootCd <= 0
                    && distance < 22 && hasLineOfSight(enemy)) {
                enemyShoot(enemy);
                enemy.shootCd = 1.2f + random.nextFloat() * 0.8f;
            }
        }
    }

    private void moveEnemy(Enemy enemy, float dx, float dz) {
        float feet = terrainHeight(enemy.x, enemy.z);
        boolean movedX = false;
        boolean movedZ = false;
        float nextX = clamp(enemy.x + dx, -36, 36);
        if (!collides(nextX, enemy.z, 0.35f, feet, 1.8f)) {
            enemy.x = nextX;
            movedX = true;
        }
        float nextZ = clamp(enemy.z + dz, -36, 36);
        if (!collides(enemy.x, nextZ, 0.35f, feet, 1.8f)) {
            enemy.z = nextZ;
            movedZ = true;
        }
        if (!movedX && !movedZ) {
            float strafeX = -dz;
            float strafeZ = dx;
            float sideX = clamp(enemy.x + strafeX, -36, 36);
            if (!collides(sideX, enemy.z, 0.35f, feet, 1.8f)) {
                enemy.x = sideX;
            }
            float sideZ = clamp(enemy.z + strafeZ, -36, 36);
            if (!collides(enemy.x, sideZ, 0.35f, feet, 1.8f)) {
                enemy.z = sideZ;
            }
        }
    }

    private void enemyShoot(Enemy enemy) {
        float startY = terrainHeight(enemy.x, enemy.z) + 1.5f;
        float dx = playerX - enemy.x;
        float dy = getPlayerEyeY() - startY;
        float dz = playerZ - enemy.z;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length == 0) {
            return;
        }
        dx /= length;
        dy /= length;
        dz /= length;
        dx += (random.nextFloat() - 0.5f) * 0.06f;
        dy += (random.nextFloat() - 0.5f) * 0.04f;
        dz += (random.nextFloat() - 0.5f) * 0.06f;
        length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        bullets.add(new Bullet(enemy.x, startY, enemy.z, dx / length, dy / length, dz / length,
                25.0f, 8, false));
    }

    private boolean hasLineOfSight(Enemy enemy) {
        float startY = terrainHeight(enemy.x, enemy.z) + 1.5f;
        float endY = getPlayerEyeY();
        for (float t = 0.1f; t < 1.0f; t += 0.08f) {
            float x = enemy.x + (playerX - enemy.x) * t;
            float y = startY + (endY - startY) * t;
            float z = enemy.z + (playerZ - enemy.z) * t;
            if (pointInObstacle(x, y, z)) {
                return false;
            }
        }
        return true;
    }

    private void tryShoot() {
        if (paused || gameOver || victory || reloading || fireCooldown > 0) {
            return;
        }
        if (ammo[currentWeapon] <= 0) {
            startReload();
            return;
        }
        ammo[currentWeapon]--;
        fireCooldown = FIRE_INTERVAL[currentWeapon];
        float pitch = camPitch + recoil;
        float cosPitch = (float) Math.cos(pitch);
        float dirX = (float) -Math.sin(camYaw) * cosPitch;
        float dirY = (float) Math.sin(pitch);
        float dirZ = (float) -Math.cos(camYaw) * cosPitch;
        float startY = getPlayerEyeY();
        bullets.add(new Bullet(playerX + dirX * 0.6f, startY + dirY * 0.6f,
                playerZ + dirZ * 0.6f, dirX, dirY, dirZ,
                BULLET_SPEED[currentWeapon], WEAPON_DAMAGE[currentWeapon], true));
        recoil = Math.min(0.22f, recoil + (currentWeapon == 2 ? 0.09f : 0.035f));
        if (eventListener != null) {
            eventListener.onShot(currentWeapon);
        }
    }

    private void startReload() {
        if (paused || gameOver || victory || reloading
                || ammo[currentWeapon] >= MAGAZINE_SIZE[currentWeapon]
                || reserve[currentWeapon] <= 0) {
            return;
        }
        reloading = true;
        reloadTimer = RELOAD_TIME[currentWeapon];
        if (eventListener != null) {
            eventListener.onReload();
        }
    }

    private void updateBullets(float dt) {
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet bullet = bullets.get(i);
            bullet.x += bullet.dx * bullet.speed * dt;
            bullet.y += bullet.dy * bullet.speed * dt;
            bullet.z += bullet.dz * bullet.speed * dt;
            bullet.life -= dt;
            boolean remove = bullet.life <= 0
                    || Math.abs(bullet.x) > 40 || Math.abs(bullet.z) > 40
                    || bullet.y < terrainHeight(bullet.x, bullet.z);
            if (!remove && pointInObstacle(bullet.x, bullet.y, bullet.z)) {
                spawnImpact(bullet.x, bullet.y, bullet.z);
                if (eventListener != null) {
                    eventListener.onImpact();
                }
                remove = true;
            }
            if (!remove && bullet.fromPlayer) {
                for (Enemy enemy : enemies) {
                    if (enemy.state == EnemyState.DEAD) {
                        continue;
                    }
                    float enemyY = terrainHeight(enemy.x, enemy.z) + 1.0f;
                    float dx = enemy.x - bullet.x;
                    float dy = enemyY - bullet.y;
                    float dz = enemy.z - bullet.z;
                    if (dx * dx + dy * dy + dz * dz < 0.8f) {
                        enemy.hp -= bullet.damage;
                        spawnImpact(bullet.x, bullet.y, bullet.z);
                        remove = true;
                        if (enemy.hp <= 0) {
                            enemy.state = EnemyState.DEAD;
                            kills++;
                            spawnExplosion(enemy.x, enemyY, enemy.z);
                            if (eventListener != null) {
                                eventListener.onEnemyKilled();
                            }
                        }
                        break;
                    }
                }
            } else if (!remove) {
                float playerY = getPlayerFeetY() + 0.9f;
                float dx = playerX - bullet.x;
                float dy = playerY - bullet.y;
                float dz = playerZ - bullet.z;
                if (dx * dx + dy * dy + dz * dz < 0.45f) {
                    playerHP -= bullet.damage;
                    spawnImpact(bullet.x, bullet.y, bullet.z);
                    if (eventListener != null) {
                        eventListener.onPlayerHit();
                    }
                    remove = true;
                }
            }
            if (remove) {
                bullets.remove(i);
            }
        }
    }

    private void updateParticles(float dt) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle particle = particles.get(i);
            particle.x += particle.vx * dt;
            particle.y += particle.vy * dt;
            particle.z += particle.vz * dt;
            particle.vy -= 9.8f * dt;
            particle.life -= dt;
            if (particle.life <= 0) {
                particles.remove(i);
            }
        }
    }

    private void spawnImpact(float x, float y, float z) {
        for (int i = 0; i < 4; i++) {
            particles.add(new Particle(x, y, z,
                    (random.nextFloat() - 0.5f) * 3,
                    random.nextFloat() * 2,
                    (random.nextFloat() - 0.5f) * 3,
                    0.35f, 0.8f, 0.65f, 0.25f));
        }
    }

    private void spawnExplosion(float x, float y, float z) {
        for (int i = 0; i < 14; i++) {
            particles.add(new Particle(x, y, z,
                    (random.nextFloat() - 0.5f) * 7,
                    random.nextFloat() * 5,
                    (random.nextFloat() - 0.5f) * 7,
                    0.8f, 1.0f, 0.25f + random.nextFloat() * 0.4f, 0.05f));
        }
    }

    private void drawScene(float dt) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        updateCamera(dt);

        Matrix.setIdentityM(modelMatrix, 0);
        drawMesh(terrainMesh, 0.38f, 0.48f, 0.25f, 1.0f);

        float extractionY = terrainHeight(EXTRACTION_X, EXTRACTION_Z);
        float pulse = 0.65f + (float) Math.sin(time * 4) * 0.25f;
        drawCube(EXTRACTION_X, extractionY + 0.08f, EXTRACTION_Z,
                4.0f, 0.16f, 4.0f, 0, 0.1f, pulse, 0.2f);

        for (Obstacle obstacle : obstacles) {
            float base = terrainHeight(obstacle.x, obstacle.z) + obstacle.yOffset;
            drawCube(obstacle.x, base + obstacle.h / 2, obstacle.z,
                    obstacle.w, obstacle.h, obstacle.d, 0,
                    obstacle.r, obstacle.g, obstacle.b, obstacle.pattern);
        }

        for (Enemy enemy : enemies) {
            if (enemy.state == EnemyState.DEAD) {
                float base = terrainHeight(enemy.x, enemy.z);
                drawCube(enemy.x, base + 0.15f, enemy.z,
                        0.9f, 0.25f, 0.55f, (float) Math.toDegrees(enemy.yaw),
                        0.3f, 0.08f, 0.08f);
            } else {
                drawSoldier(enemy.x, enemy.z, terrainHeight(enemy.x, enemy.z),
                        enemy.yaw, enemy.moveAmount, false, enemy.animationPhase);
            }
        }

        if (!firstPerson) {
            drawSoldier(playerX, playerZ, getPlayerFeetY(), playerYaw, playerMoveAmount, true, animationPhase);
        }

        for (Bullet bullet : bullets) {
            drawSphere(bullet.x, bullet.y, bullet.z, 0.13f,
                    bullet.fromPlayer ? 1.0f : 1.0f,
                    bullet.fromPlayer ? 0.9f : 0.1f,
                    bullet.fromPlayer ? 0.1f : 0.1f);
        }
        for (Particle particle : particles) {
            drawSphere(particle.x, particle.y, particle.z, 0.09f,
                    particle.r, particle.g, particle.b);
        }
    }

    private void updateCamera(float dt) {
        float eyeY = getPlayerEyeY();
        float pitch = camPitch + recoil;
        float cosPitch = (float) Math.cos(pitch);
        float dirX = (float) -Math.sin(camYaw) * cosPitch;
        float dirY = (float) Math.sin(pitch);
        float dirZ = (float) -Math.cos(camYaw) * cosPitch;
        float bob = playerMoveAmount * (float) Math.sin(animationPhase * 2.0f) * 0.045f;
        float camX;
        float camY;
        float camZ;
        float targetX;
        float targetY;
        float targetZ;

        if (firstPerson) {
            camX = playerX;
            camY = eyeY + bob - landingDip;
            camZ = playerZ;
            targetX = camX + dirX * 10;
            targetY = camY + dirY * 10;
            targetZ = camZ + dirZ * 10;
        } else {
            float distance = aiming ? 3.0f : 8.0f;
            float forwardX = (float) -Math.sin(camYaw);
            float forwardZ = (float) -Math.cos(camYaw);
            camX = playerX - forwardX * distance;
            camZ = playerZ - forwardZ * distance;
            camY = eyeY + 2.0f + (float) Math.sin(camPitch) * distance * 0.5f + bob - landingDip;
            float minimumY = terrainHeight(camX, camZ) + 0.5f;
            if (camY < minimumY) {
                camY = minimumY;
            }
            targetX = playerX + dirX * 8;
            targetY = eyeY + dirY * 8;
            targetZ = playerZ + dirZ * 8;
        }

        float smoothingRate = firstPerson ? 18.0f : 10.0f;
        float smoothing = cameraInitialized
                ? 1.0f - (float) Math.exp(-smoothingRate * dt) : 1.0f;
        smoothCamX += (camX - smoothCamX) * smoothing;
        smoothCamY += (camY - smoothCamY) * smoothing;
        smoothCamZ += (camZ - smoothCamZ) * smoothing;
        smoothTargetX += (targetX - smoothTargetX) * smoothing;
        smoothTargetY += (targetY - smoothTargetY) * smoothing;
        smoothTargetZ += (targetZ - smoothTargetZ) * smoothing;
        cameraInitialized = true;
        float minimumSmoothY = terrainHeight(smoothCamX, smoothCamZ) + 0.3f;
        if (smoothCamY < minimumSmoothY) {
            smoothCamY = minimumSmoothY;
        }

        Matrix.setLookAtM(viewMatrix, 0, smoothCamX, smoothCamY, smoothCamZ,
                smoothTargetX, smoothTargetY, smoothTargetZ, 0, 1, 0);
        GLES20.glUniform3f(viewPosHandle, smoothCamX, smoothCamY, smoothCamZ);
        float targetFov = aiming ? (currentWeapon == 2 ? 30.0f : 45.0f) : 60.0f;
        currentFov += (targetFov - currentFov) * (1.0f - (float) Math.exp(-8.0f * dt));
        Matrix.perspectiveM(projectionMatrix, 0, currentFov,
                (float) screenWidth / screenHeight, 0.1f, 150.0f);
    }

    private void drawSoldier(float x, float z, float baseY, float yaw,
                             float moveAmount, boolean player, float phase) {
        Matrix.setIdentityM(parentMatrix, 0);
        Matrix.translateM(parentMatrix, 0, x, baseY, z);
        Matrix.rotateM(parentMatrix, 0, (float) Math.toDegrees(yaw), 0, 1, 0);
        if (player && crouching) {
            Matrix.scaleM(parentMatrix, 0, 1.0f, 0.75f, 1.0f);
        }
        float swing = (float) Math.sin(phase) * 0.65f * moveAmount;
        float idle = (float) Math.sin(time * 2.0f) * 0.02f;
        float legSwing = player && !onGround ? 0.35f : swing;
        float otherLegSwing = player && !onGround ? -0.2f : -swing;
        float armSwing = player && aiming ? 1.15f : -swing * 0.6f;
        float otherArmSwing = player && aiming ? 1.15f : swing * 0.6f;
        float weaponY = player && aiming ? 1.35f : 1.15f;
        float weaponZ = player && aiming ? -0.65f : -0.45f;
        float bodyR = player ? 0.2f : 0.55f;
        float bodyG = player ? 0.35f : 0.15f;
        float bodyB = player ? 0.18f : 0.12f;
        float legsR = player ? 0.12f : 0.2f;
        float legsG = player ? 0.16f : 0.12f;
        float legsB = player ? 0.1f : 0.1f;
        float helmetR = player ? 0.15f : 0.3f;
        float helmetG = player ? 0.2f : 0.08f;
        float helmetB = player ? 0.12f : 0.08f;

        drawPart(0, 1.1f + idle, 0, 0, 0.65f, 0.8f, 0.35f, bodyR, bodyG, bodyB);
        drawPart(0, 1.75f + idle, 0, 0, 0.42f, 0.42f, 0.42f, 0.65f, 0.5f, 0.35f);
        drawPart(0, 1.95f + idle, 0, 0, 0.48f, 0.16f, 0.48f, helmetR, helmetG, helmetB);
        drawPart(-0.18f, 0.35f, 0, legSwing, 0.22f, 0.7f, 0.25f, legsR, legsG, legsB);
        drawPart(0.18f, 0.35f, 0, otherLegSwing, 0.22f, 0.7f, 0.25f, legsR, legsG, legsB);
        drawPart(-0.45f, 1.15f + idle, 0, armSwing, 0.18f, 0.65f, 0.18f, bodyR, bodyG, bodyB);
        drawPart(0.45f, 1.15f + idle, 0, otherArmSwing, 0.18f, 0.65f, 0.18f, bodyR, bodyG, bodyB);
        drawPart(0.35f, weaponY, weaponZ, 0, 0.12f, 0.12f, 0.8f, 0.08f, 0.08f, 0.08f);
    }

    private void drawPart(float tx, float ty, float tz, float rotationX,
                          float sx, float sy, float sz, float r, float g, float b) {
        Matrix.setIdentityM(localMatrix, 0);
        Matrix.translateM(localMatrix, 0, tx, ty, tz);
        if (rotationX != 0) {
            Matrix.rotateM(localMatrix, 0, rotationX, 1, 0, 0);
        }
        Matrix.scaleM(localMatrix, 0, sx, sy, sz);
        Matrix.multiplyMM(modelMatrix, 0, parentMatrix, 0, localMatrix, 0);
        drawMesh(cubeMesh, r, g, b, 0);
    }

    private void drawCube(float x, float y, float z, float sx, float sy, float sz,
                          float yawDegrees, float r, float g, float b) {
        drawCube(x, y, z, sx, sy, sz, yawDegrees, r, g, b, 0);
    }

    private void drawCube(float x, float y, float z, float sx, float sy, float sz,
                          float yawDegrees, float r, float g, float b, float pattern) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        if (yawDegrees != 0) {
            Matrix.rotateM(modelMatrix, 0, yawDegrees, 0, 1, 0);
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        drawMesh(cubeMesh, r, g, b, pattern);
    }

    private void drawSphere(float x, float y, float z, float scale, float r, float g, float b) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, scale, scale, scale);
        drawMesh(sphereMesh, r, g, b, 0);
    }

    private void drawMesh(Mesh mesh, float r, float g, float b, float pattern) {
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, viewMatrix, 0);
        Matrix.multiplyMM(mvpMatrix, 0, mvpMatrix, 0, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(modelHandle, 1, false, modelMatrix, 0);
        GLES20.glUniform1f(patternHandle, pattern);

        int stride = mesh.strideFloats * 4;
        java.nio.FloatBuffer positions = mesh.vertices.duplicate();
        positions.position(0);
        java.nio.FloatBuffer normals = mesh.vertices.duplicate();
        normals.position(3);

        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, stride, positions);
        GLES20.glEnableVertexAttribArray(normalHandle);
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, stride, normals);
        GLES20.glVertexAttrib3f(colorHandle, r, g, b);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.indexCount,
                GLES20.GL_UNSIGNED_SHORT, mesh.indices.duplicate());
        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(normalHandle);
    }

    private boolean collides(float x, float z, float radius, float feet, float height) {
        for (Obstacle obstacle : obstacles) {
            if (!obstacle.solid) {
                continue;
            }
            float base = terrainHeight(obstacle.x, obstacle.z) + obstacle.yOffset;
            if (feet < base + obstacle.h && feet + height > base) {
                if (x > obstacle.x - obstacle.w / 2 - radius
                        && x < obstacle.x + obstacle.w / 2 + radius
                        && z > obstacle.z - obstacle.d / 2 - radius
                        && z < obstacle.z + obstacle.d / 2 + radius) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean pointInObstacle(float x, float y, float z) {
        for (Obstacle obstacle : obstacles) {
            if (!obstacle.solid) {
                continue;
            }
            float base = terrainHeight(obstacle.x, obstacle.z) + obstacle.yOffset;
            if (x > obstacle.x - obstacle.w / 2 && x < obstacle.x + obstacle.w / 2
                    && z > obstacle.z - obstacle.d / 2 && z < obstacle.z + obstacle.d / 2
                    && y > base && y < base + obstacle.h) {
                return true;
            }
        }
        return false;
    }

    private float getPlayerFeetY() {
        return terrainHeight(playerX, playerZ) + jumpOffset;
    }

    private float getPlayerEyeY() {
        return getPlayerFeetY() + (crouching ? 1.0f : 1.6f);
    }

    private void initObstacles() {
        obstacles.clear();
        obstacles.add(new Obstacle(-7, 8, 5, 1.2f, 1.0f, 0.55f, 0.55f, 0.5f));
        obstacles.add(new Obstacle(7, 8, 5, 1.2f, 1.0f, 0.55f, 0.55f, 0.5f));
        obstacles.add(new Obstacle(-7, -8, 5, 1.2f, 1.0f, 0.55f, 0.55f, 0.5f));
        obstacles.add(new Obstacle(7, -8, 5, 1.2f, 1.0f, 0.55f, 0.55f, 0.5f));
        createAbandonedBuilding(-18, -16, 10, 8, 4.0f);
        createAbandonedBuilding(18, 16, 10, 8, 4.0f);
        createWatchtower(0, -20);
        obstacles.add(new Obstacle(-20, 18, 1.5f, 1.5f, 1.5f, 0.45f, 0.35f, 0.2f));
        obstacles.add(new Obstacle(20, -18, 1.5f, 1.5f, 1.5f, 0.45f, 0.35f, 0.2f));
        obstacles.add(new Obstacle(0, 4, 1.5f, 1.5f, 1.5f, 0.45f, 0.35f, 0.2f));
    }

    private void createAbandonedBuilding(float cx, float cz, float width, float depth, float height) {
        float thickness = 0.3f;
        float doorWidth = 2.2f;
        float doorHeight = 2.5f;
        float windowWidth = 1.4f;
        float r = 0.48f;
        float g = 0.46f;
        float b = 0.42f;
        float frontZ = cz + depth / 2;
        float backZ = cz - depth / 2;
        float leftX = cx - width / 2;
        float rightX = cx + width / 2;
        float frontSegment = (width - doorWidth) / 2;
        float leftCenter = cx - doorWidth / 2 - frontSegment / 2;
        float rightCenter = cx + doorWidth / 2 + frontSegment / 2;
        obstacles.add(new Obstacle(leftCenter, frontZ, 0, frontSegment, height, thickness, r, g, b, 2, true));
        obstacles.add(new Obstacle(rightCenter, frontZ, 0, frontSegment, height, thickness, r, g, b, 2, true));
        obstacles.add(new Obstacle(cx, frontZ, doorHeight, doorWidth, height - doorHeight, thickness, r, g, b, 2, true));
        obstacles.add(new Obstacle(cx, backZ, 0, width, 1.0f, thickness, r, g, b, 2, true));
        obstacles.add(new Obstacle(cx, backZ, 2.2f, width, height - 2.2f, thickness, r, g, b, 2, true));
        float backSegment = (width - 2 * windowWidth) / 3;
        for (int i = 0; i < 3; i++) {
            float centerX = leftX + backSegment / 2 + i * (backSegment + windowWidth);
            obstacles.add(new Obstacle(centerX, backZ, 1.0f, backSegment, 1.2f, thickness, r, g, b, 2, true));
        }
        float sideSegment = (depth - windowWidth) / 2;
        for (int side = 0; side < 2; side++) {
            float wallX = side == 0 ? leftX : rightX;
            obstacles.add(new Obstacle(wallX, cz, 0, thickness, 1.0f, depth, r, g, b, 2, true));
            obstacles.add(new Obstacle(wallX, cz, 2.2f, thickness, height - 2.2f, depth, r, g, b, 2, true));
            for (int i = 0; i < 2; i++) {
                float centerZ = cz - depth / 2 + sideSegment / 2 + i * (sideSegment + windowWidth);
                obstacles.add(new Obstacle(wallX, centerZ, 1.0f, thickness, 1.2f, sideSegment, r, g, b, 2, true));
            }
        }
        obstacles.add(new Obstacle(cx - width * 0.25f, cz, height,
                width * 0.45f, 0.2f, depth, 0.38f, 0.36f, 0.33f, 2, true));
        obstacles.add(new Obstacle(cx + width * 0.25f, cz - depth * 0.25f, height,
                width * 0.45f, 0.2f, depth * 0.5f, 0.38f, 0.36f, 0.33f, 2, true));
        obstacles.add(new Obstacle(cx, cz, 0.02f, width - 0.6f, 0.04f, depth - 0.6f,
                0.25f, 0.24f, 0.22f, 2, false));
        for (int i = 0; i < 14; i++) {
            float rubbleX = cx + (random.nextFloat() - 0.5f) * (width + 4);
            float rubbleZ = cz + (random.nextFloat() - 0.5f) * (depth + 4);
            float size = 0.2f + random.nextFloat() * 0.45f;
            obstacles.add(new Obstacle(rubbleX, rubbleZ, 0, size, size * 0.6f, size,
                    0.35f, 0.32f, 0.28f, 2, false));
        }
        obstacles.add(new Obstacle(cx, cz, height - 0.15f, width - 1.0f, 0.15f, 0.18f,
                0.2f, 0.18f, 0.16f, 2, false));
    }

    private void createWatchtower(float x, float z) {
        float leg = 0.35f;
        float height = 5.0f;
        float r = 0.32f;
        float g = 0.32f;
        float b = 0.34f;
        for (int ix = -1; ix <= 1; ix += 2) {
            for (int iz = -1; iz <= 1; iz += 2) {
                obstacles.add(new Obstacle(x + ix * 1.2f, z + iz * 1.2f, 0,
                        leg, height, leg, r, g, b, 2, true));
                obstacles.add(new Obstacle(x + ix * 1.2f, z + iz * 1.2f, height,
                        leg, 2.0f, leg, r, g, b, 2, true));
            }
        }
        obstacles.add(new Obstacle(x, z, height, 3.0f, 0.25f, 3.0f, r, g, b, 2, true));
        obstacles.add(new Obstacle(x, z, height + 2.0f, 3.4f, 0.2f, 3.4f,
                0.25f, 0.25f, 0.27f, 2, true));
    }

    private void initEnemies() {
        float[][] positions = {
                {-12, 12}, {12, 12}, {-12, -12}, {12, -12}, {0, -16}, {20, 0}
        };
        for (float[] position : positions) {
            Enemy enemy = new Enemy(position[0], position[1]);
            enemies.add(enemy);
            choosePatrolTarget(enemy);
        }
    }

    private void choosePatrolTarget(Enemy enemy) {
        enemy.patrolX = clamp(enemy.x + (random.nextFloat() - 0.5f) * 16, -32, 32);
        enemy.patrolZ = clamp(enemy.z + (random.nextFloat() - 0.5f) * 16, -32, 32);
    }

    private Mesh createTerrainMesh() {
        int n = TERRAIN_N;
        float[] vertices = new float[n * n * 6];
        short[] indices = new short[(n - 1) * (n - 1) * 6];
        int vi = 0;
        int ii = 0;
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                float worldX = (x / (float) (n - 1) - 0.5f) * TERRAIN_SCALE;
                float worldZ = (z / (float) (n - 1) - 0.5f) * TERRAIN_SCALE;
                float worldY = terrainHeight(worldX, worldZ);
                float epsilon = 0.5f;
                float hx = terrainHeight(worldX + epsilon, worldZ)
                        - terrainHeight(worldX - epsilon, worldZ);
                float hz = terrainHeight(worldX, worldZ + epsilon)
                        - terrainHeight(worldX, worldZ - epsilon);
                float nx = -hx / (2 * epsilon);
                float ny = 1.0f;
                float nz = -hz / (2 * epsilon);
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= length;
                ny /= length;
                nz /= length;
                vertices[vi++] = worldX;
                vertices[vi++] = worldY;
                vertices[vi++] = worldZ;
                vertices[vi++] = nx;
                vertices[vi++] = ny;
                vertices[vi++] = nz;
            }
        }
        for (int z = 0; z < n - 1; z++) {
            for (int x = 0; x < n - 1; x++) {
                int i0 = z * n + x;
                int i1 = i0 + 1;
                int i2 = i0 + n;
                int i3 = i2 + 1;
                indices[ii++] = (short) i0;
                indices[ii++] = (short) i2;
                indices[ii++] = (short) i1;
                indices[ii++] = (short) i1;
                indices[ii++] = (short) i2;
                indices[ii++] = (short) i3;
            }
        }
        return new Mesh(vertices, indices, 6);
    }

    private float terrainHeight(float x, float z) {
        return (float) (Math.sin(x * 0.1f) * Math.cos(z * 0.08f) * 2.0f
                + Math.sin(x * 0.04f + z * 0.05f) * 1.5f
                + Math.cos(x * 0.2f) * Math.sin(z * 0.15f) * 0.5f);
    }

    private int loadTexture(int resourceId) {
        Bitmap bitmap = null;
        try {
            bitmap = BitmapFactory.decodeResource(context.getResources(), resourceId);
            if (bitmap == null) {
                return 0;
            }
            int[] textures = new int[1];
            GLES20.glGenTextures(1, textures, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                    GLES20.GL_LINEAR_MIPMAP_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER,
                    GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S,
                    GLES20.GL_REPEAT);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T,
                    GLES20.GL_REPEAT);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
            return textures[0];
        } catch (Exception e) {
            Log.e(TAG, "Texture load failed", e);
            return 0;
        } finally {
            if (bitmap != null) {
                bitmap.recycle();
            }
        }
    }

    private int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return shader;
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

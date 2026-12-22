package com.victor.mascota;

import java.util.Random;

/** Autonomous walking and optional manual movement. All time values are seconds. */
final class MotionController {
    static final float AUTO_SPEED_DP = 35f;
    static final float MANUAL_SPEED_DP = 90f;
    static final float JUMP_SECONDS = .70f;
    final Random random;
    float x = .5f, y = .55f;
    float heading, phase, gait, lift;
    boolean manual;
    private float inputX, inputY, autoX, autoY;
    private float pause = 1.7f, walk, jumpTime;
    private boolean jumping;

    MotionController(Random random) { this.random = random; }

    void setManual(boolean enabled) {
        manual = enabled;
        inputX = inputY = 0;
        pause = 1.5f;
        walk = 0;
    }

    void setInput(float vx, float vy) {
        if (!manual) return;
        float length = (float) Math.hypot(vx, vy);
        if (length > 1f) { vx /= length; vy /= length; }
        inputX = vx;
        inputY = vy;
    }

    boolean jump() {
        if (!manual || jumping) return false;
        jumping = true;
        jumpTime = 0;
        return true;
    }

    private float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }

    private float angleTowards(float current, float target, float maxStep) {
        float difference = (float) Math.atan2(Math.sin(target - current), Math.cos(target - current));
        return current + clamp(difference, -maxStep, maxStep);
    }

    private void beginPause() {
        walk = 0;
        pause = 1.4f + random.nextFloat() * 1.4f;
        autoX = autoY = 0;
    }

    private void beginWalk(float width, float height) {
        // Pick a target inside the usable screen, so turning at an edge is not a bounce.
        float targetX = .08f + .84f * random.nextFloat();
        float targetY = .08f + .84f * random.nextFloat();
        float vx = (targetX - x) * width, vy = (targetY - y) * height;
        float length = (float) Math.hypot(vx, vy);
        if (length < 1f) { beginPause(); return; }
        autoX = vx / length; autoY = vy / length;
        walk = 3.2f + 2.8f * random.nextFloat();
    }

    void tick(float elapsed, float width, float height, float density) {
        float dt = clamp(elapsed, 0, .05f);
        width = Math.max(1f, width);
        height = Math.max(1f, height);
        float vx = 0, vy = 0;
        boolean walkingThisTick = false;
        if (manual) {
            vx = inputX; vy = inputY;
        } else if (pause > 0) {
            pause = Math.max(0, pause - dt);
        } else {
            if (walk <= 0) beginWalk(width, height);
            vx = autoX; vy = autoY;
            walkingThisTick = pause == 0;
            walk -= dt;
        }

        float speed = (manual ? MANUAL_SPEED_DP : AUTO_SPEED_DP) * density;
        float nextX = clamp(x + vx * speed * dt / width, 0, 1);
        float nextY = clamp(y + vy * speed * dt / height, 0, 1);
        float actualX = (nextX - x) * width, actualY = (nextY - y) * height;
        x = nextX; y = nextY;
        boolean moving = Math.hypot(actualX, actualY) > .02;
        if (walkingThisTick && (walk <= 0 || !moving ||
                (vx < 0 && x <= 0) || (vx > 0 && x >= 1) ||
                (vy < 0 && y <= 0) || (vy > 0 && y >= 1))) {
            beginPause();
        }

        float target = moving ? (float) Math.atan2(actualX, actualY) : 0f;
        heading = angleTowards(heading, target, dt * 5.2f);
        float targetGait = moving ? clamp((float)Math.hypot(vx, vy), 0, 1) : 0;
        gait += (targetGait - gait) * Math.min(1, dt * 11);
        phase = (phase + dt * (manual ? 9f : 6.8f) * gait) % 6.2831855f;
        if (gait < .01f) gait = 0;

        if (jumping) {
            jumpTime = Math.min(JUMP_SECONDS, jumpTime + dt);
            float progress = jumpTime / JUMP_SECONDS;
            lift = .70f * 4f * progress * (1f - progress);
            if (progress >= 1f) { lift = 0; jumping = false; }
        } else {
            lift = 0;  // exactly on the ground, never a rebound
        }
    }
}

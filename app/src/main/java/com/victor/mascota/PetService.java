package com.victor.mascota;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.Button;
import java.util.*;

public class PetService extends Service {
    private WindowManager wm;
    private PetView pet;
    private Button toggle, jumpButton;
    private Joystick joystick;
    private WindowManager.LayoutParams petParams, toggleParams, joystickParams, jumpParams;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MotionController motion = new MotionController(new Random());
    private final Rect lastBounds = new Rect();
    private PowerManager power;
    private boolean active;
    private long last;
    private int size;

    @Override public IBinder onBind(Intent intent) { return null; }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (pet != null) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("pet", "Mascota activa", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PetService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "pet")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("Mascota Viva")
                .setContentText("Mascota sobre la pantalla")
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Detener", stop).build()).build());

        if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        wm = getSystemService(WindowManager.class);
        power = getSystemService(PowerManager.class);
        size = dp(112);
        try {
            pet = new PetView();
            petParams = params(size, size, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            petParams.alpha = Build.VERSION.SDK_INT >= 31 ?
                    Math.min(.75f, getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch()) : .75f;
            wm.addView(pet, petParams);

            toggle = controlButton("Control");
            toggle.setContentDescription("Tomar el control de la mascota");
            toggle.setOnClickListener(v -> changeMode(!motion.manual));
            toggleParams = params(dp(94), dp(44), 0);
            wm.addView(toggle, toggleParams);
            placeControls(safeBounds());
            active = true;
            last = SystemClock.uptimeMillis();
            handler.post(tick);
        } catch (RuntimeException e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private WindowManager.LayoutParams params(int w, int h, int extra) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                WindowManager.LayoutParams.FLAG_SPLIT_TOUCH | extra, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    private Button controlButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(6), 0, dp(6), 0);
        b.setElevation(dp(2));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xe82f3748);
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), 0x9affffff);
        b.setBackground(bg);
        return b;
    }

    private Rect safeBounds() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = wm.getCurrentWindowMetrics();
            Rect b = new Rect(metrics.getBounds());
            Insets insets = metrics.getWindowInsets()
                    .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            b.inset(insets.left, insets.top, insets.right, insets.bottom);
            return b;
        }
        android.util.DisplayMetrics display = new android.util.DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(display);
        int statusId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int top = statusId == 0 ? 0 : getResources().getDimensionPixelSize(statusId);
        return new Rect(0, top, display.widthPixels, display.heightPixels + top);
    }

    private void placeControls(Rect b) {
        if (toggle != null) {
            toggleParams.x = Math.max(b.left, b.right - toggleParams.width - dp(12));
            toggleParams.y = b.top + dp(10);
            wm.updateViewLayout(toggle, toggleParams);
        }
        if (joystick != null) {
            joystickParams.x = b.left + dp(12);
            joystickParams.y = Math.max(b.top, b.bottom - joystickParams.height - dp(18));
            wm.updateViewLayout(joystick, joystickParams);
        }
        if (jumpButton != null) {
            jumpParams.x = Math.max(b.left, b.right - jumpParams.width - dp(16));
            jumpParams.y = Math.max(b.top, b.bottom - jumpParams.height - dp(30));
            wm.updateViewLayout(jumpButton, jumpParams);
        }
        lastBounds.set(b);
    }

    private void changeMode(boolean enabled) {
        motion.setManual(enabled);
        toggle.setText(enabled ? "Soltar" : "Control");
        toggle.setContentDescription(enabled ? "Devolver al paseo automático" : "Tomar el control de la mascota");
        if (!enabled) {
            remove(joystick); joystick = null;
            remove(jumpButton); jumpButton = null;
            return;
        }
        try {
            joystick = new Joystick();
            joystickParams = params(dp(118), dp(118), 0);
            wm.addView(joystick, joystickParams);

            jumpButton = controlButton("Saltar");
            jumpButton.setContentDescription("Hacer un salto");
            jumpParams = params(dp(88), dp(48), 0);
            jumpButton.setOnClickListener(v -> motion.jump());
            wm.addView(jumpButton, jumpParams);
            placeControls(safeBounds());
        } catch (RuntimeException e) {
            changeMode(false);
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active || pet == null) return;
            final long now = SystemClock.uptimeMillis();
            float dt = Math.min(.05f, (now - last) / 1000f);
            last = now;
            if (!power.isInteractive()) {
                if (joystick != null) joystick.reset();
                handler.postDelayed(this, 500);
                return;
            }
            if (!android.provider.Settings.canDrawOverlays(PetService.this)) { stopSelf(); return; }

            try {
                Rect b = safeBounds();
                if (!lastBounds.equals(b)) placeControls(b);
                final int aw = Math.max(1, b.width() - size);
                final int ah = Math.max(1, b.height() - size);
                motion.tick(dt, aw, ah, getResources().getDisplayMetrics().density);
                petParams.x = b.left + Math.round(motion.x * aw);
                petParams.y = b.top + Math.round(motion.y * ah);
                wm.updateViewLayout(pet, petParams);
                pet.invalidate();
                handler.postDelayed(this, 33);
            } catch (RuntimeException e) {
                stopSelf();
            }
        }
    };

    private void remove(View view) {
        if (wm != null && view != null && view.isAttachedToWindow()) {
            try { wm.removeViewImmediate(view); } catch (RuntimeException ignored) {}
        }
    }

    @Override public void onDestroy() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        remove(joystick); remove(jumpButton); remove(toggle); remove(pet);
        super.onDestroy();
    }

    private final class Joystick extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int pointer = -1;
        private float vx, vy;
        Joystick() {
            super(PetService.this);
            setContentDescription("Joystick de movimiento en cuatro direcciones");
            setClickable(true);
        }
        void reset() {
            pointer = -1; vx = vy = 0;
            motion.setInput(0, 0);
            invalidate();
        }
        private void steer(float x, float y) {
            float radius = Math.max(1, Math.min(getWidth(), getHeight()) * .34f);
            vx = (x - getWidth() / 2f) / radius;
            vy = (y - getHeight() / 2f) / radius;
            float length = (float) Math.hypot(vx, vy);
            if (length > 1) { vx /= length; vy /= length; }
            if (length < .17f) motion.setInput(0, 0);
            else motion.setInput(vx, vy);
            invalidate();
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    pointer = e.getPointerId(0);
                    steer(e.getX(), e.getY()); return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    int index = e.findPointerIndex(pointer);
                    if (index >= 0) steer(e.getX(index), e.getY(index));
                    return true;
                case android.view.MotionEvent.ACTION_POINTER_UP:
                    if (e.getPointerId(e.getActionIndex()) == pointer) reset();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    reset(); performClick(); return true;
                case android.view.MotionEvent.ACTION_CANCEL:
                    reset(); return true;
                default: return true;
            }
        }
        @Override public boolean performClick() { super.performClick(); return true; }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(5);
            p.setStyle(Paint.Style.FILL); p.setColor(0xba222b3b);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1.3f)); p.setColor(0x9effffff);
            c.drawCircle(cx, cy, r, p);
            p.setColor(0x50ffffff);
            c.drawCircle(cx, cy, r * .60f, p);
            p.setStyle(Paint.Style.FILL); p.setColor(0xffe6edf7);
            float range = r * .66f;
            c.drawCircle(cx + vx * range, cy + vy * range, r * .29f, p);
        }
    }

    /** Existing projected 3D mascot, with idle stance and a single manual jump. */
    private final class PetView extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final ArrayList<Ball> balls = new ArrayList<>();
        PetView() { super(PetService.this); }
        final class Ball {
            float x,y,z,r,ry; int color;
            Ball(float a,float b,float d,float e,float f,int g){ x=a;y=b;z=d;r=e;ry=f;color=g; }
        }
        void ball(float x,float y,float z,float r,float ry,int col){ balls.add(new Ball(x,y,z,r,ry,col)); }
        void limb(float x,float y,float z,float a,float b,float d,float r,int col){
            for(int i=0;i<=7;i++){ float t=i/7f; ball(x+(a-x)*t,y+(b-y)*t,z+(d-z)*t,r,r,col); }
        }
        float depth(Ball b){ return (float)(-b.x*Math.sin(motion.heading)+b.z*Math.cos(motion.heading)); }
        @Override protected void onDraw(Canvas c){
            float scale=getWidth()/3.6f, ox=getWidth()/2f, oy=getHeight()*.85f;
            balls.clear();
            int dark=0xff42454f, white=0xfff0eee3;
            float step=(float)Math.sin(motion.phase)*motion.gait;
            for(int side:new int[]{-1,1}){
                float k=step*side;
                limb(side*.23f,.65f,0,side*.23f,.13f+Math.max(0,k)*.17f,k*.43f,.12f,dark);
                ball(side*.23f,.13f+Math.max(0,k)*.17f,k*.43f+.1f,.17f,.11f,dark);
                limb(side*.35f,1.12f,0,side*.51f,.83f,-k*.32f,.11f,dark);
            }
            for(int i=0;i<12;i++){
                float t=i/11f;
                ball(0,.65f+t*1.18f,-.35f-t*.72f,.17f+.16f*(float)Math.sin(t*Math.PI),.23f,dark);
                ball(0,.7f+t*1.18f,-.32f-t*.72f,.09f,.12f,white);
            }
            ball(0,.94f,0,.4f,.48f,dark); ball(0,.9f,.28f,.25f,.31f,white);
            ball(0,1.59f,0,.52f,.46f,dark);
            for(int side:new int[]{-1,1}){
                ball(side*.38f,1.98f,0,.19f,.19f,dark); ball(side*.38f,1.98f,.12f,.1f,.11f,0xffcf9ba9);
                ball(side*.21f,1.65f,.43f,.12f,.15f,white); ball(side*.21f,1.65f,.54f,.06f,.08f,0xff15151b);
            }
            ball(0,1.9f,.29f,.13f,.16f,white); ball(0,1.46f,.43f,.26f,.16f,white);
            ball(0,1.54f,.62f,.1f,.07f,0xff17171a);
            paint.setShader(null); paint.setColor(0x44000000);
            c.drawOval(ox-scale*.65f,oy-3,ox+scale*.65f,oy+scale*.13f,paint);
            balls.sort(Comparator.comparingDouble(this::depth));
            for(Ball b:balls){
                float z=depth(b),xx=(float)(b.x*Math.cos(motion.heading)+b.z*Math.sin(motion.heading));
                float s=scale*(1+z*.08f),cx=ox+xx*s,cy=oy-(b.y+motion.lift)*s+z*s*.22f;
                c.save(); c.translate(cx,cy); c.scale(b.r*s,b.ry*s);
                paint.setShader(new RadialGradient(-.35f,-.4f,1.45f,
                        new int[]{b.color,b.color,0xff20212a},new float[]{0,.48f,1},Shader.TileMode.CLAMP));
                c.drawCircle(0,0,1,paint); c.restore();
            }
            paint.setShader(null);
        }
    }
}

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
        size = dp(128);
        try {
            pet = new PetView();
            petParams = params(size, size, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            petParams.alpha = Build.VERSION.SDK_INT >= 31 ?
                    Math.min(.8f, getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch()) : 1f;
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
                WindowManager.LayoutParams.FLAG_SPLIT_TOUCH |
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | extra, PixelFormat.TRANSLUCENT);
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

    /** Colorful projected mascot; all contours are drawn at native screen resolution. */
    private final class PetView extends View {
        private static final int FUR = 0xffed8038;
        private static final int DARK_FUR = 0xff9c401e;
        private static final int CREAM = 0xffffe8bf;
        private static final int INNER_EAR = 0xfffb9683;
        private static final int EYE = 0xff24191b;
        private static final int SCARF = 0xff14b6ae;
        private static final int OUTLINE = 0xff713714;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        final ArrayList<Part> parts = new ArrayList<>();
        private float sin, cos, scale, ox, oy;
        PetView() { super(PetService.this); }
        final class Part {
            float x,y,z, r,ry, ex,ey,ez;
            int color;
            boolean capsule, line;
            Part(float a,float b,float d,float e,float f,int g,boolean edge){
                x=a;y=b;z=d;r=e;ry=f;color=g;line=edge;
            }
        }
        void ball(float x,float y,float z,float r,float ry,int col){
            parts.add(new Part(x,y,z,r,ry,col,true));
        }
        void detail(float x,float y,float z,float r,float ry,int col){
            parts.add(new Part(x,y,z,r,ry,col,false));
        }
        void limb(float x,float y,float z,float a,float b,float d,float r,int col){
            Part part = new Part(x,y,z,r,r,col,true);
            part.capsule=true;part.ex=a;part.ey=b;part.ez=d;
            parts.add(part);
        }
        float depth(float x,float z){ return -x*sin+z*cos; }
        float depth(Part p){
            if (p.capsule) return (depth(p.x,p.z)+depth(p.ex,p.ez))*.5f;
            return depth(p.x,p.z);
        }
        float sx(float x,float z){
            float d=depth(x,z);
            return ox+(x*cos+z*sin)*scale*(1+d*.08f);
        }
        float sy(float x,float y,float z){
            float d=depth(x,z), s=scale*(1+d*.08f);
            return oy-(y+motion.lift)*s+d*s*.22f;
        }
        int tint(int color,float amount){
            int r=Color.red(color),g=Color.green(color),b=Color.blue(color);
            if(amount>0){r=Math.round(r+(255-r)*amount);g=Math.round(g+(255-g)*amount);b=Math.round(b+(255-b)*amount);}
            else{float k=1+amount;r=Math.round(r*k);g=Math.round(g*k);b=Math.round(b*k);}
            return Color.rgb(r,g,b);
        }
        void drawPart(Canvas c,Part p){
            float d=depth(p),s=scale*(1+d*.08f);
            float cx=sx(p.x,p.z),cy=sy(p.x,p.y,p.z);
            float edge=Math.max(.85f,dp(.9f));
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            if(p.capsule){
                float ex=sx(p.ex,p.ez),ey=sy(p.ex,p.ey,p.ez);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(p.r*s*2+edge*2);
                paint.setColor(OUTLINE);c.drawLine(cx,cy,ex,ey,paint);
                paint.setStrokeWidth(p.r*s*2);
                paint.setColor(p.color);c.drawLine(cx,cy,ex,ey,paint);
                paint.setStyle(Paint.Style.FILL);
                return;
            }
            float rx=p.r*s,ry=p.ry*s;
            // Thin warm outlines remain sharp against light or dark wallpaper.
            RectF oval=new RectF(cx-rx,cy-ry,cx+rx,cy+ry);
            if(p.line&&rx>edge*2){
                paint.setColor(p.color==CREAM?tint(CREAM,-.28f):OUTLINE);
                c.drawOval(cx-rx-edge,cy-ry-edge,cx+rx+edge,cy+ry+edge,paint);
            }
            if(p.color==EYE||!p.line){
                paint.setColor(p.color);
            } else {
                // Short, warm tonal range rather than the old grey/black gradient.
                paint.setShader(new LinearGradient(cx,cy-ry,cx,cy+ry,
                    new int[]{tint(p.color,.28f),p.color,tint(p.color,-.19f)},
                    new float[]{0,.48f,1},Shader.TileMode.CLAMP));
            }
            c.drawOval(oval,paint);
            paint.setShader(null);
        }
        @Override protected void onDraw(Canvas c){
            scale=getWidth()/3.6f;ox=getWidth()/2f;oy=getHeight()*.86f;
            sin=(float)Math.sin(motion.heading);cos=(float)Math.cos(motion.heading);
            parts.clear();
            float step=(float)Math.sin(motion.phase)*motion.gait;
            for(int side:new int[]{-1,1}){
                float k=step*side, foot=.13f+Math.max(0,k)*.17f;
                limb(side*.23f,.65f,0,side*.23f,foot,k*.43f,.12f,DARK_FUR);
                ball(side*.23f,foot,k*.43f+.1f,.19f,.105f,DARK_FUR);
                limb(side*.35f,1.12f,0,side*.52f,.83f,-k*.32f,.11f,FUR);
                ball(side*.52f,.82f,-k*.32f,.12f,.135f,DARK_FUR);
            }
            // Ringed tail in warm orange and butter cream, keeping the original curved silhouette.
            for(int i=0;i<9;i++){
                float t=i/8f;
                float r=.17f+.16f*(float)Math.sin(t*Math.PI);
                ball(0,.65f+t*1.18f,-.35f-t*.72f,r,.23f,
                    i==8?DARK_FUR:(i%4<2?FUR:0xffe6a650));
            }
            ball(0,.94f,0,.4f,.48f,FUR);
            ball(0,.9f,.28f,.25f,.31f,CREAM);
            // A small turquoise collar provides a clear, vivid accent.
            ball(0,1.27f,.10f,.37f,.105f,SCARF);
            ball(.14f,1.21f,.31f,.10f,.14f,SCARF);
            ball(0,1.59f,0,.52f,.46f,FUR);
            for(int side:new int[]{-1,1}){
                ball(side*.38f,1.98f,0,.19f,.19f,DARK_FUR);
                ball(side*.38f,1.98f,.12f,.115f,.12f,INNER_EAR);
                ball(side*.21f,1.65f,.43f,.14f,.155f,CREAM);
                detail(side*.21f,1.65f,.56f,.071f,.086f,EYE);
                detail(side*.21f-.018f,1.682f,.635f,.021f,.024f,Color.WHITE);
            }
            ball(0,1.90f,.29f,.125f,.15f,CREAM);
            ball(0,1.46f,.43f,.265f,.157f,CREAM);
            detail(0,1.54f,.62f,.099f,.068f,EYE);
            detail(-.025f,1.56f,.68f,.024f,.014f,0xffffded0);
            // A compact contact shadow, not a blurred halo.
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(0x350c0805);
            c.drawOval(ox-scale*.62f,oy-2,ox+scale*.62f,oy+scale*.11f,paint);
            parts.sort(Comparator.comparingDouble(this::depth));
            for(Part part:parts) drawPart(c,part);
            paint.setShader(null);
        }
    }
}

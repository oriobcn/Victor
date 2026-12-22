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
    private Button toggle, jumpButton, surpriseButton;
    private Joystick joystick;
    private WindowManager.LayoutParams petParams, toggleParams, joystickParams, jumpParams, surpriseParams;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MotionController motion = new MotionController(new Random());
    private final Rect lastBounds = new Rect();
    private PowerManager power;
    private boolean active;
    private long last, lastPrefsCheck;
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
        size = dp(178);
        motion.setQuiet(getSharedPreferences("mascota", MODE_PRIVATE).getBoolean("quiet", false));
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
            surpriseButton = controlButton("Sorpresa");
            surpriseButton.setContentDescription("Pedir una nueva actividad a la mascota");
            surpriseButton.setOnClickListener(v -> {
                if (motion.manual) changeMode(false);
                motion.surprise();
            });
            surpriseParams = params(dp(100), dp(44), 0);
            wm.addView(surpriseButton, surpriseParams);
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
        if (surpriseButton != null) {
            surpriseParams.x = Math.max(b.left, toggleParams.x - surpriseParams.width - dp(7));
            surpriseParams.y = toggleParams.y;
            wm.updateViewLayout(surpriseButton, surpriseParams);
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
                if (now-lastPrefsCheck>1200) {
                    lastPrefsCheck=now;
                    motion.setQuiet(getSharedPreferences("mascota", MODE_PRIVATE).getBoolean("quiet", false));
                }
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
        remove(joystick); remove(jumpButton); remove(toggle); remove(surpriseButton); remove(pet);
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
        private float sin, cos, scale, ox, oy, sway;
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
            return ox+sway+(x*cos+z*sin)*scale*(1+d*.08f);
        }
        float sy(float x,float y,float z){
            float d=depth(x,z), s=scale*(1+d*.08f);
            float rideHeight=motion.activity==MotionController.Activity.SKATE?.12f:.48f;
            return oy-(y+motion.lift+motion.riding*rideHeight-motion.seated*.40f)*s+d*s*.22f;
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
        private void coloredRect(Canvas c,RectF rect,float radius,int color,int border){
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(border);
            c.drawRoundRect(new RectF(rect.left-dp(1),rect.top-dp(1),rect.right+dp(1),rect.bottom+dp(1)),radius,radius,paint);
            paint.setColor(color);c.drawRoundRect(rect,radius,radius,paint);
        }
        private void chairBack(Canvas c){
            if(motion.chair<=.001f)return;
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.chair));
            c.translate(ox,oy);c.scale(scale,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xff673a24);p.setStrokeWidth(.12f);
            c.drawLine(-.48f,-.5f,-.57f,0,p); c.drawLine(.48f,-.5f,.57f,0,p);
            c.drawLine(-.47f,-.48f,-.47f,-1.49f,p);c.drawLine(.47f,-.48f,.47f,-1.49f,p);
            p.setColor(0xff74462e);c.drawRoundRect(-.63f,-1.52f,.63f,-.73f,.13f,.13f,p);
            p.setColor(0xff27a6a0);c.drawRoundRect(-.55f,-1.44f,.55f,-.80f,.09f,.09f,p);
            p.setColor(0xff75ddd0);c.drawRoundRect(-.48f,-1.35f,.48f,-.88f,.08f,.08f,p);
            p.setColor(0xff764425);c.drawRoundRect(-.67f,-.59f,.67f,-.39f,.08f,.08f,p);
            p.setColor(0xffffb455);c.drawRoundRect(-.61f,-.59f,.61f,-.46f,.07f,.07f,p);
            c.restoreToCount(layer);
        }
        private void rocketCraft(Canvas c){
            if(motion.rocket<=.001f)return;
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.rocket));
            c.translate(ox,oy-scale*.37f);c.scale(scale*motion.rocketDirection,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Path path=new Path();
            if(motion.flame>0){
                float f=motion.flame;
                path.moveTo(-1.01f,-.17f);path.quadTo(-1.22f,-.2f,-1.69f*f-.98f*(1-f),0);
                path.quadTo(-1.23f,.23f,-1.01f,.16f);path.close();
                p.setColor(0xffff742b);c.drawPath(path,p);
                path.reset();path.moveTo(-1.03f,-.085f);path.lineTo(-1.03f-.48f*f,0);
                path.lineTo(-1.03f,.085f);path.close();p.setColor(0xffffe283);c.drawPath(path,p);
            }
            // Toy-like rocket: red fins, cream fuselage, pointed nose and blue porthole.
            path.reset();path.moveTo(-.90f,-.13f);path.lineTo(-.67f,-.48f);path.lineTo(-.34f,-.2f);path.close();
            p.setColor(0xffa52f3a);c.drawPath(path,p);
            path.reset();path.moveTo(-.90f,.13f);path.lineTo(-.68f,.47f);path.lineTo(-.32f,.18f);path.close();
            p.setColor(0xffd93843);c.drawPath(path,p);
            p.setColor(0xff713b37);c.drawRoundRect(-1.19f,-.20f,-.77f,.20f,.06f,.06f,p);
            p.setColor(0xff8c4838);c.drawRoundRect(-1.04f,-.36f,.81f,.36f,.32f,.32f,p);
            p.setColor(0xfffff0cf);c.drawRoundRect(-.99f,-.31f,.78f,.31f,.29f,.29f,p);
            path.reset();path.moveTo(.45f,-.30f);path.quadTo(1.05f,-.27f,1.36f,0);
            path.quadTo(1.05f,.27f,.45f,.30f);path.close();
            p.setColor(0xffbd303d);c.drawPath(path,p);
            path.reset();path.moveTo(.49f,-.24f);path.quadTo(.98f,-.21f,1.22f,-.015f);
            path.quadTo(.93f,.20f,.49f,.24f);path.close();p.setColor(0xffed5260);c.drawPath(path,p);
            p.setColor(0xff19546d);c.drawCircle(.04f,0,.21f,p);
            p.setColor(0xff64d0e9);c.drawCircle(.04f,0,.155f,p);
            p.setColor(0xffd9fbff);c.drawCircle(.00f,-.045f,.055f,p);
            p.setColor(0xffffbd5b);c.drawRoundRect(-.66f,-.20f,-.51f,.20f,.035f,.035f,p);
            c.restoreToCount(layer);
        }
        private void star(Canvas c,Paint p,float x,float y,float r,int color){
            Path q=new Path();
            for(int i=0;i<8;i++){
                double a=Math.PI*i/4-Math.PI/2;
                float rr=i%2==0?r:r*.35f;
                float px=x+(float)Math.cos(a)*rr,py=y+(float)Math.sin(a)*rr;
                if(i==0)q.moveTo(px,py);else q.lineTo(px,py);
            }
            q.close();p.setColor(color);c.drawPath(q,p);
        }
        private void miniProps(Canvas c,boolean front){
            if(motion.mini<=.001f)return;
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.mini));
            c.translate(ox,oy);c.scale(scale,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStrokeCap(Paint.Cap.ROUND);
            float t=motion.miniProgress;
            switch(motion.activity){
                case SKATE:
                    if(!front){
                        p.setColor(0xff362539);c.drawRoundRect(-1.11f,-.21f,1.11f,-.04f,.09f,.09f,p);
                        p.setColor(0xffffb03b);c.drawRoundRect(-1.04f,-.24f,1.04f,-.10f,.07f,.07f,p);
                        for(float x:new float[]{-.69f,.69f}){
                            p.setColor(0xff2e3b50);c.drawCircle(x,-.015f,.13f,p);
                            p.setColor(0xff57ded1);c.drawCircle(x,-.015f,.072f,p);
                        }
                    }
                    break;
                case BUBBLES:
                    if(!front){
                        p.setColor(0xff2d677d);c.drawRoundRect(.98f,-.48f,1.29f,-.06f,.06f,.06f,p);
                        p.setColor(0xff9de4ed);c.drawRoundRect(1.02f,-.43f,1.25f,-.12f,.045f,.045f,p);
                        p.setColor(0xfffa8bab);c.drawRoundRect(1.02f,-.54f,1.25f,-.43f,.03f,.03f,p);
                        p.setColor(0xfff08f5f);p.setStrokeWidth(.04f);p.setStyle(Paint.Style.STROKE);
                        c.drawLine(.63f,-1.11f,.99f,-1.39f,p);c.drawCircle(1.05f,-1.45f,.13f,p);
                        p.setStyle(Paint.Style.FILL);
                    } else {
                        int[] palette={0xff77e4f2,0xffffa4ce,0xfffae68a,0xffa7e8d0};
                        for(int i=0;i<6;i++){
                            float u=(t*2.15f+i*.17f)%1f;
                            float x=1.05f+(float)Math.sin((u+i*.27f)*7)*.30f;
                            float y=-1.42f-u*1.25f;
                            float r=.09f+.07f*((i%3)/2f);
                            p.setColor(0x407fdcf0);c.drawCircle(x,y,r,p);
                            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.025f);p.setColor(palette[i%4]);c.drawCircle(x,y,r,p);
                            p.setStyle(Paint.Style.FILL);p.setColor(0xfff8fffe);c.drawCircle(x-r*.28f,y-r*.38f,r*.20f,p);
                        }
                    }
                    break;
                case DANCE:
                    if(front){
                        for(int i=0;i<4;i++){
                            float u=(t*2+i*.25f)%1f;
                            float x=(i%2==0?-1:1)*(.85f+.35f*u);
                            float y=-.82f-u*1.65f;
                            p.setColor(i%2==0?0xffffa64b:0xff5fe2ce);
                            c.drawOval(x-.10f,y-.07f,x+.08f,y+.06f,p);
                            p.setStrokeWidth(.048f);c.drawLine(x+.065f,y,x+.065f,y-.27f,p);
                            c.drawLine(x+.065f,y-.27f,x+.19f,y-.22f,p);
                        }
                        star(c,p,-.97f,-2.36f,.15f,0xffffdf7b);
                        star(c,p,1.10f,-1.96f,.12f,0xfff79abc);
                    }
                    break;
                case TELESCOPE:
                    if(!front){
                        p.setColor(0xff78563b);p.setStrokeWidth(.082f);
                        c.drawLine(1.00f,-.85f,.74f,0,p);c.drawLine(1.00f,-.85f,1.28f,0,p);
                        c.drawLine(1.00f,-.85f,1.01f,-.04f,p);
                        c.save();c.translate(1.02f,-1.22f);c.rotate(-38);
                        p.setColor(0xff825030);c.drawRoundRect(-.46f,-.18f,.59f,.18f,.09f,.09f,p);
                        p.setColor(0xffffbe60);c.drawRoundRect(-.42f,-.14f,.55f,.14f,.07f,.07f,p);
                        p.setColor(0xff1d6572);c.drawRoundRect(.30f,-.19f,.60f,.19f,.065f,.065f,p);
                        p.setColor(0xff93e4eb);c.drawOval(.46f,-.12f,.59f,.12f,p);
                        p.setColor(0xff1d6572);c.drawRoundRect(-.49f,-.10f,-.33f,.10f,.05f,.05f,p);
                        c.restore();
                    } else {
                        for(int i=0;i<3;i++){
                            float r=.065f+.045f*(.5f+.5f*(float)Math.sin(t*18+i*2));
                            star(c,p,1.20f+i*.13f,-2.32f-i*.22f,r,0xffffdc7e);
                        }
                    }
                    break;
                case NAP:
                    if(!front){
                        p.setColor(0xff674f86);c.drawOval(-.86f,-.32f,.86f,.08f,p);
                        p.setColor(0xffb49ae8);c.drawOval(-.80f,-.35f,.80f,.02f,p);
                        p.setColor(0xffdbc8ff);c.drawOval(-.64f,-.34f,.52f,-.20f,p);
                    }else{
                        p.setColor(0xfffbe39a);c.drawCircle(.98f,-2.48f,.19f,p);
                        p.setColor(0xfff7ce77);c.drawCircle(.94f,-2.51f,.11f,p);
                        star(c,p,1.31f,-2.25f,.095f,0xffa9e3ed);
                    }
                    break;
                case PRESENT:
                    if(!front){
                        float open=Math.min(1,Math.max(0,(t-.18f)*4.5f));
                        p.setColor(0xff86503d);c.drawRoundRect(.65f,-.64f,1.40f,-.05f,.055f,.055f,p);
                        p.setColor(0xffec6a87);c.drawRoundRect(.69f,-.60f,1.36f,-.08f,.04f,.04f,p);
                        p.setColor(0xffffd168);c.drawRect(.99f,-.60f,1.10f,-.08f,p);
                        c.save();c.translate(.98f,-.63f-.38f*open);c.rotate(-20*open);
                        p.setColor(0xffb74162);c.drawRoundRect(-.42f,-.14f,.45f,.04f,.04f,.04f,p);
                        p.setColor(0xffffbd5c);c.drawRoundRect(-.06f,-.16f,.06f,.05f,.025f,.025f,p);
                        p.setColor(0xffffd572);c.drawOval(-.24f,-.26f,0,-.12f,p);c.drawOval(0,-.26f,.24f,-.12f,p);
                        c.restore();
                    } else if(t>.18f&&t<.86f){
                        float u=(t-.18f)/.68f;
                        for(int i=0;i<8;i++){
                            float a=(float)(i*Math.PI/4);
                            float xx=1.0f+(float)Math.cos(a)*u*.65f, yy=-.87f-(float)Math.sin(a)*u*.7f-u*.72f;
                            star(c,p,xx,yy,.12f*(1-u)+.035f,i%2==0?0xffffd16a:0xff57e2c7);
                        }
                    }
                    break;
                default:break;
            }
            c.restoreToCount(layer);
        }
        @Override protected void onDraw(Canvas c){
            scale=getWidth()/3.6f;ox=getWidth()/2f;oy=getHeight()*.86f;
            boolean dancing=motion.activity==MotionController.Activity.DANCE;
            boolean napping=motion.activity==MotionController.Activity.NAP;
            float dance=dancing?(float)Math.sin(motion.miniProgress*Math.PI*8)*motion.mini:0;
            sway=dance*scale*.10f;
            sin=(float)Math.sin(motion.heading);cos=(float)Math.cos(motion.heading);
            parts.clear();
            float step=(float)Math.sin(motion.phase)*motion.gait+dance*.55f;
            for(int side:new int[]{-1,1}){
                float k=step*side;
                float pose=Math.max(motion.seated,motion.riding);
                float foot=.13f+Math.max(0,k)*.17f+.38f*motion.seated+.03f*motion.riding;
                float hipX=side*(.23f+.16f*motion.riding);
                float footZ=k*.43f*(1-pose)+.43f*pose;
                if(pose>.001f){
                    float kneeY=.33f+.28f*pose;
                    limb(hipX,.65f,0,hipX,kneeY,.31f*pose,.12f,DARK_FUR);
                    limb(hipX,kneeY,.31f*pose,hipX,foot,footZ,.12f,DARK_FUR);
                }else limb(hipX,.65f,0,hipX,foot,footZ,.12f,DARK_FUR);
                ball(hipX,foot,footZ+.1f,.19f,.105f,DARK_FUR);
                float gesture=dancing?(.38f+side*dance*.32f)*motion.mini:0;
                if(side==1&&(motion.activity==MotionController.Activity.BUBBLES||motion.activity==MotionController.Activity.TELESCOPE||motion.activity==MotionController.Activity.PRESENT))
                    gesture=.42f*motion.mini;
                float handX=side*(.52f+gesture*.23f),handY=.83f+gesture;
                limb(side*.35f,1.12f,0,handX,handY,-k*.32f,.11f,FUR);
                ball(handX,handY,-k*.32f,.12f,.135f,DARK_FUR);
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
                detail(side*.21f,1.65f,.56f,.071f,napping&&motion.seated>.5f?.016f:.086f,EYE);
                if(!napping||motion.seated<=.5f)detail(side*.21f-.018f,1.682f,.635f,.021f,.024f,Color.WHITE);
            }
            ball(0,1.90f,.29f,.125f,.15f,CREAM);
            ball(0,1.46f,.43f,.265f,.157f,CREAM);
            detail(0,1.54f,.62f,.099f,.068f,EYE);
            detail(-.025f,1.56f,.68f,.024f,.014f,0xffffded0);
            // A compact contact shadow, not a blurred halo.
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(0x350c0805);
            if(motion.rocket<.001f || motion.flame<.001f)
                c.drawOval(ox-scale*.62f,oy-2,ox+scale*.62f,oy+scale*.11f,paint);
            chairBack(c);
            rocketCraft(c);
            miniProps(c,false);
            parts.sort(Comparator.comparingDouble(this::depth));
            for(Part part:parts) drawPart(c,part);
            miniProps(c,true);
            paint.setShader(null);
        }
    }
}

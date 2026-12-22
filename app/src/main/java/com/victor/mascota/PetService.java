package com.victor.mascota;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.view.inputmethod.InputMethodManager;
import android.text.InputFilter;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.*;

public class PetService extends Service {
    private WindowManager wm;
    private PetView pet;
    private Button toggle, jumpButton, surpriseButton, talkButton;
    private LinearLayout commandPanel;
    private EditText commandInput;
    private DoorView doorView;
    private Joystick joystick;
    private WindowManager.LayoutParams petParams, toggleParams, joystickParams, jumpParams, surpriseParams, talkParams, doorParams;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MotionController motion = new MotionController(new Random());
    private final PetBrain brain=new PetBrain(new Random());
    private MotionController.Activity observed=MotionController.Activity.NONE;
    private SharedPreferences prefs;
    private String speech=""; private long speechUntil;
    private TextToSpeech tts; private boolean ttsReady;
    private float baseOpacity=1;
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
        if (pet != null) {
            if(intent!=null&&"COMMAND".equals(intent.getAction()))handleCommand(intent.getStringExtra("message"));
            return START_NOT_STICKY;
        }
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
        prefs=getSharedPreferences("mascota",MODE_PRIVATE);
        size=dp(prefs.getInt("size",178));
        loadBrain();
        motion.setQuiet(prefs.getBoolean("quiet",false));
        try {
            pet = new PetView();
            petParams = params(size, size, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            baseOpacity = Build.VERSION.SDK_INT >= 31 ?
                    Math.min(.8f, getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch()) : 1f;
            petParams.alpha=baseOpacity;
            wm.addView(pet, petParams);

            toggle = controlButton("Control");
            toggle.setContentDescription("Tomar el control de la mascota");
            toggle.setOnClickListener(v -> changeMode(!motion.manual));
            toggleParams = params(dp(82), dp(42), 0);
            wm.addView(toggle, toggleParams);
            surpriseButton = controlButton("Sorpresa");
            surpriseButton.setContentDescription("Pedir una nueva actividad a la mascota");
            surpriseButton.setOnClickListener(v -> {
                if (motion.manual) changeMode(false);
                motion.surprise();
            });
            surpriseParams = params(dp(88), dp(42), 0);
            wm.addView(surpriseButton, surpriseParams);
            talkButton=controlButton("Hablar");
            talkButton.setContentDescription("Escribir una orden a la ardilla");
            talkButton.setOnClickListener(v->showCommands());
            talkParams=params(dp(78),dp(42),0);
            wm.addView(talkButton,talkParams);
            placeControls(safeBounds());
            active = true;
            last = SystemClock.uptimeMillis();
            handler.post(tick);
            if(intent!=null&&"COMMAND".equals(intent.getAction()))handleCommand(intent.getStringExtra("message"));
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
        if(talkButton!=null){
            talkParams.x=Math.max(b.left,surpriseParams.x-talkParams.width-dp(6));
            talkParams.y=surpriseParams.y;
            if(talkParams.x==b.left&&talkParams.x+talkParams.width>surpriseParams.x)talkParams.y+=dp(46);
            wm.updateViewLayout(talkButton,talkParams);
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

    private void loadBrain(){
        brain.total=prefs.getInt("moments",0);brain.interactions=prefs.getInt("interactions",0);
        brain.energy=Math.max(0,Math.min(10,prefs.getFloat("energy",7)));
        for(MotionController.Activity a:MotionController.Activity.values()){
            brain.seen.put(a,prefs.getInt("seen_"+a.name(),0));
            brain.requested.put(a,prefs.getInt("requested_"+a.name(),0));
        }
        motion.setPersonality(brain.mood(),brain.favorite());
    }
    private void saveBrain(){
        if(prefs==null)return;
        SharedPreferences.Editor e=prefs.edit().putInt("moments",brain.total).putInt("interactions",brain.interactions)
            .putFloat("energy",brain.energy).putString("mood",brain.moodText())
            .putString("favorite",PetBrain.label(brain.favorite()));
        for(MotionController.Activity a:MotionController.Activity.values()){
            e.putInt("seen_"+a.name(),brain.count(brain.seen,a));
            e.putInt("requested_"+a.name(),brain.count(brain.requested,a));
        }
        e.apply();motion.setPersonality(brain.mood(),brain.favorite());
    }
    private void say(String text,boolean direct){
        speech=text;speechUntil=SystemClock.uptimeMillis()+(direct?3600:2200);
        if(direct&&prefs.getBoolean("voice",false)){
            if(tts==null){
                tts=new TextToSpeech(this,status->{
                    if(status==TextToSpeech.SUCCESS&&tts!=null){
                        try{
                            for(Voice voice:tts.getVoices()){
                                if(voice.getLocale().getLanguage().equals("es")&&!voice.isNetworkConnectionRequired()){
                                    tts.setVoice(voice);tts.setSpeechRate(1.05f);ttsReady=true;break;
                                }
                            }
                            if(ttsReady&&prefs.getBoolean("voice",false))
                                tts.speak(speech,TextToSpeech.QUEUE_FLUSH,null,"mascota");
                        }catch(RuntimeException ignored){}
                    }
                });
            } else if(ttsReady)tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"mascota");
        }
    }
    private void handleCommand(String text){
        PetBrain.Reply reply=brain.interpret(text);
        switch(reply.action){
            case ACTIVITY:
                if(motion.manual)changeMode(false);
                motion.requestActivity(reply.activity);
                break;
            case SURPRISE:
                if(motion.manual)changeMode(false);
                motion.surprise();break;
            case QUIET:
                if(motion.manual)changeMode(false);
                prefs.edit().putBoolean("quiet",true).apply();motion.setQuiet(true);break;
            case AUTO:
                if(motion.manual)changeMode(false);
                prefs.edit().putBoolean("quiet",false).apply();motion.setQuiet(false);break;
            case CONTROL:if(!motion.manual)changeMode(true);break;
            case JUMP:motion.commandJump();break;
            case REPLY:break;
        }
        saveBrain();say(reply.text,true);
    }
    private void closeCommands(){
        if(commandInput!=null){
            try{getSystemService(InputMethodManager.class).hideSoftInputFromWindow(commandInput.getWindowToken(),0);}catch(RuntimeException ignored){}
        }
        remove(commandPanel);commandPanel=null;commandInput=null;
    }
    private void showCommands(){
        if(commandPanel!=null){closeCommands();return;}
        try{
            commandPanel=new LinearLayout(this);commandPanel.setOrientation(LinearLayout.VERTICAL);
            commandPanel.setPadding(dp(13),dp(12),dp(13),dp(10));
            GradientDrawable bg=new GradientDrawable();bg.setColor(0xff263347);bg.setCornerRadius(dp(18));commandPanel.setBackground(bg);
            TextView title=new TextView(this);title.setText("Dile algo a la ardilla");title.setTextColor(0xffffdca5);title.setTextSize(15);commandPanel.addView(title);
            commandInput=new EditText(this);commandInput.setSingleLine(true);commandInput.setTextColor(Color.WHITE);
            commandInput.setHintTextColor(0xffb7c6d9);commandInput.setHint("Ej.: ve en bici");commandInput.setTextSize(15);
            commandInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
            commandPanel.addView(commandInput);
            LinearLayout actions=new LinearLayout(this);
            Button send=controlButton("Enviar");Button close=controlButton("Cerrar");
            actions.addView(send,new LinearLayout.LayoutParams(0,dp(42),1));
            actions.addView(close,new LinearLayout.LayoutParams(0,dp(42),1));commandPanel.addView(actions);
            send.setOnClickListener(v->{String message=commandInput.getText().toString();closeCommands();handleCommand(message);});
            close.setOnClickListener(v->closeCommands());
            Rect b=safeBounds();
            WindowManager.LayoutParams cp=params(Math.min(dp(310),b.width()-dp(20)),WindowManager.LayoutParams.WRAP_CONTENT,0);
            cp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            cp.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE;
            cp.x=b.left+(b.width()-cp.width)/2;cp.y=b.top+dp(65);wm.addView(commandPanel,cp);
            commandInput.requestFocus();commandInput.post(()->{if(commandInput!=null)getSystemService(InputMethodManager.class).showSoftInput(commandInput,InputMethodManager.SHOW_IMPLICIT);});
        }catch(RuntimeException e){closeCommands();}
    }
    private float syncDoor(Rect b,int aw,int ah){
        float petOpacity=baseOpacity*motion.petVisible;
        if(motion.doorAlpha<=.001f){
            if(doorView!=null){remove(doorView);doorView=null;}
            return petOpacity;
        }
        if(doorView==null){
            doorView=new DoorView();doorParams=params(dp(100),dp(146),WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            doorParams.alpha=0;wm.addView(doorView,doorParams);
        }
        doorParams.x=b.left+Math.round(motion.doorX*aw)+(size-doorParams.width)/2;
        doorParams.y=b.top+Math.round(motion.doorY*ah)+size-doorParams.height;
        float doorOpacity=baseOpacity*motion.doorAlpha;
        Rect pr=new Rect(petParams.x,petParams.y,petParams.x+size,petParams.y+size);
        Rect dr=new Rect(doorParams.x,doorParams.y,doorParams.x+doorParams.width,doorParams.y+doorParams.height);
        if(Build.VERSION.SDK_INT>=31&&Rect.intersects(pr,dr)){
            float split=1-(float)Math.sqrt(1-baseOpacity);
            doorOpacity=Math.min(doorOpacity,split);petOpacity=Math.min(petOpacity,split);
        }
        doorParams.alpha=doorOpacity;wm.updateViewLayout(doorView,doorParams);doorView.invalidate();
        return petOpacity;
    }
    private final class DoorView extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        DoorView(){super(PetService.this);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),left=w*.20f,right=w*.80f,top=h*.1f,bottom=h*.95f;
            p.setColor(0x44000000);c.drawOval(w*.09f,h*.89f,w*.91f,h*.99f,p);
            p.setColor(0xff74412d);c.drawRoundRect(left-dp(3),top-dp(2),right+dp(3),bottom,dp(9),dp(9),p);
            p.setColor(0xff213846);c.drawRoundRect(left,top,right,bottom-dp(4),dp(7),dp(7),p);
            float panelRight=left+(right-left)*(1-.88f*motion.doorOpen);
            p.setColor(0xffee8e39);c.drawRoundRect(left,top+dp(1),panelRight,bottom-dp(5),dp(5),dp(5),p);
            if(motion.doorOpen<.8f){
                p.setColor(0xfffbc46c);c.drawRoundRect(left+dp(3),top+dp(5),Math.max(left+dp(4),panelRight-dp(3)),h*.48f,dp(4),dp(4),p);
                p.setColor(0xff754627);c.drawCircle(panelRight-dp(4),h*.57f,dp(2.5f),p);
            }
            p.setColor(0xff9ad6ce);c.drawRoundRect(left-dp(2),top-dp(4),right+dp(2),top+dp(3),dp(4),dp(4),p);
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
                    motion.setQuiet(prefs.getBoolean("quiet",false));
                    int preferred=dp(prefs.getInt("size",178));
                    if(preferred!=size){size=preferred;petParams.width=petParams.height=size;}
                }
                Rect b = safeBounds();
                if (!lastBounds.equals(b)) placeControls(b);
                final int aw = Math.max(1, b.width() - size);
                final int ah = Math.max(1, b.height() - size);
                motion.tick(dt, aw, ah, getResources().getDisplayMetrics().density);
                if(motion.activity!=observed){
                    observed=motion.activity;
                    if(observed!=MotionController.Activity.NONE){brain.observe(observed);saveBrain();if(brain.total%3==0&&SystemClock.uptimeMillis()>speechUntil)say(brain.announce(observed),false);}
                }
                petParams.x = b.left + Math.round(motion.x * aw);
                petParams.y = b.top + Math.round(motion.y * ah);
                petParams.alpha=syncDoor(b,aw,ah);
                wm.updateViewLayout(pet, petParams);
                pet.invalidate();
                handler.postDelayed(this, motion.gait>0||motion.activity!=MotionController.Activity.NONE||motion.manual?16:33);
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
        closeCommands();remove(doorView);remove(joystick); remove(jumpButton); remove(toggle); remove(surpriseButton);remove(talkButton); remove(pet);
        if(tts!=null){tts.stop();tts.shutdown();}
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
            float rideHeight=motion.activity==MotionController.Activity.SKATE?.12f:
                motion.activity==MotionController.Activity.BIKE?.25f:
                motion.activity==MotionController.Activity.BALLOON?-.08f:-.15f;
            return oy-(y*(1-motion.landing*.085f)+motion.lift+motion.riding*rideHeight-motion.seated*.40f)*s+d*s*.22f;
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
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeCap(Paint.Cap.ROUND);
            // Side profile: the back rises to the left of the squirrel and remains exposed.
            p.setColor(0xff673a24);p.setStrokeWidth(.12f);
            c.drawLine(-.65f,-.5f,-.77f,0,p);c.drawLine(.51f,-.5f,.66f,0,p);
            c.drawLine(-.51f,-.52f,-.68f,-1.62f,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff74462e);
            c.drawRoundRect(-.90f,-1.67f,-.54f,-.66f,.11f,.11f,p);
            p.setColor(0xff29a99f);c.drawRoundRect(-.84f,-1.59f,-.60f,-.72f,.08f,.08f,p);
            p.setColor(0xff764425);c.drawRoundRect(-.64f,-.59f,.69f,-.40f,.08f,.08f,p);
            p.setColor(0xffffb455);c.drawRoundRect(-.59f,-.60f,.64f,-.46f,.07f,.07f,p);
            c.restoreToCount(layer);
        }
        private void chairFront(Canvas c){
            if(motion.chair<=.001f)return;
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.chair));
            c.translate(ox,oy);c.scale(scale,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(.10f);
            p.setColor(0xff814b2b);c.drawLine(.67f,-.45f,.79f,-.01f,p);
            p.setColor(0xffffcd83);c.drawRoundRect(-.61f,-.51f,.69f,-.43f,.04f,.04f,p);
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
            p.setColor(0xff2e3b4b);c.drawOval(-.42f,-.43f,.34f,-.18f,p);
            p.setColor(0xff526575);c.drawOval(-.33f,-.39f,.26f,-.24f,p);
            c.restoreToCount(layer);
        }
        private void rocketSeatFront(Canvas c){
            if(motion.rocket<=.001f||motion.riding<=.001f)return;
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.rocket*motion.riding));
            c.translate(ox,oy-scale*.37f);c.scale(scale*motion.rocketDirection,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xffaa4247);
            c.drawRoundRect(-.44f,-.30f,.39f,.09f,.12f,.12f,p);
            p.setColor(0xfff6d69d);c.drawRoundRect(-.39f,-.26f,.34f,.03f,.105f,.105f,p);
            p.setColor(0xffbf5b49);c.drawRoundRect(-.39f,-.26f,.34f,-.19f,.04f,.04f,p);
            p.setColor(0xff405d6a);c.drawRoundRect(.28f,-.42f,.44f,-.23f,.04f,.04f,p);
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
                case ACORN:
                    if(!front){
                        p.setColor(0xff9d6130);c.drawOval(.66f,-.30f,.99f,-.04f,p);p.setColor(0xff704727);c.drawOval(.65f,-.32f,1.0f,-.18f,p);
                        p.setColor(0xffb77939);c.drawOval(1.05f,-.26f,1.32f,-.02f,p);p.setColor(0xff694724);c.drawOval(1.04f,-.30f,1.33f,-.14f,p);
                    }else{
                        float chew=(float)Math.sin(t*35)*.035f;
                        p.setColor(0xffda963f);c.drawOval(.38f,-1.22f+chew,.68f,-.87f+chew,p);
                        p.setColor(0xff784d2c);c.drawOval(.36f,-1.25f+chew,.70f,-1.09f+chew,p);
                        p.setStrokeWidth(.045f);c.drawLine(.54f,-1.26f+chew,.61f,-1.36f+chew,p);
                    }
                    break;
                case FISH:
                    if(!front){
                        p.setColor(0xff387f90);c.drawOval(.38f,-.27f,1.54f,.07f,p);p.setColor(0xff76cfe0);c.drawOval(.45f,-.24f,1.47f,.03f,p);
                        p.setColor(0xff8c6237);p.setStrokeWidth(.055f);c.drawLine(.45f,-1.13f,1.33f,-1.78f,p);
                        p.setColor(0xffe6edf0);p.setStrokeWidth(.022f);c.drawLine(1.33f,-1.78f,1.23f,-.18f,p);
                        p.setColor(0xfff06c60);c.drawCircle(1.23f,-.20f,.055f,p);
                    }else if(t>.62f){
                        float up=(float)Math.sin((t-.62f)/.38f*Math.PI)*.34f;
                        p.setColor(0xffff9a48);c.drawOval(1.0f,-.20f-up,1.30f,-.05f-up,p);
                        Path tail=new Path();tail.moveTo(1.25f,-.13f-up);tail.lineTo(1.39f,-.23f-up);tail.lineTo(1.37f,-.03f-up);tail.close();c.drawPath(tail,p);
                        p.setColor(0xff25363e);c.drawCircle(1.06f,-.14f-up,.024f,p);
                    }
                    break;
                case UMBRELLA:
                case RAIN:
                    if(!front){
                        if(motion.activity==MotionController.Activity.UMBRELLA){
                            p.setColor(0xff533d59);p.setStrokeWidth(.045f);c.drawLine(.64f,-1.16f,.64f,-2.36f,p);
                            p.setColor(0xffbd4d85);c.drawArc(-.36f,-2.85f,1.62f,-1.91f,180,180,true,p);
                            p.setColor(0xffff91b1);c.drawArc(-.29f,-2.81f,1.55f,-1.91f,180,180,true,p);
                        }
                    }else{
                        float cx=motion.activity==MotionController.Activity.UMBRELLA?.52f:0;
                        p.setColor(0xff6d8294);c.drawRoundRect(cx-.65f,-2.91f,cx+.69f,-2.51f,.19f,.19f,p);
                        p.setColor(0xffa4bacd);c.drawCircle(cx-.35f,-2.73f,.24f,p);c.drawCircle(cx-.05f,-2.83f,.31f,p);c.drawCircle(cx+.29f,-2.76f,.27f,p);c.drawCircle(cx+.47f,-2.65f,.20f,p);
                        for(int i=0;i<8;i++){
                            float u=(t*4.8f+i*.17f)%1f;float rx=cx-.59f+i*.165f;
                            float yy=-2.43f+u*1.72f;
                            if(motion.activity==MotionController.Activity.UMBRELLA&&yy>-2.25f&&rx>-.32f&&rx<1.57f)continue;
                            p.setColor(0xff69c8f6);p.setStrokeWidth(.036f);c.drawLine(rx,yy,rx-.045f,yy+.15f,p);
                        }
                        if(t>.12f){p.setColor(0x885ebad8);c.drawOval(-.48f,-.08f,.50f,.04f,p);}
                    }
                    break;
                case DRUM:
                    if(!front){
                        p.setColor(0xff8a4548);c.drawRoundRect(-.35f,-.59f,.42f,-.06f,.09f,.09f,p);
                        p.setColor(0xffee724f);c.drawRoundRect(-.30f,-.55f,.37f,-.10f,.07f,.07f,p);
                        p.setColor(0xffffe2a8);c.drawOval(-.34f,-.67f,.42f,-.42f,p);
                        p.setColor(0xfff7bd68);c.drawOval(-.28f,-.62f,.35f,-.46f,p);
                    }else{
                        p.setColor(0xffad7034);p.setStrokeWidth(.04f);
                        for(int i=0;i<2;i++){
                            float a=(float)Math.sin(t*31+i*Math.PI)*.24f;
                            c.drawLine(i==0?-.50f:.50f,-.94f,i==0?-.08f:.13f,-.58f-a,p);
                        }
                        star(c,p,-.84f,-1.96f,.12f,0xffffe17b);star(c,p,.90f,-1.76f,.11f,0xff69decf);
                    }
                    break;
                case PAINT:
                    if(!front){
                        p.setColor(0xff8e5e37);p.setStrokeWidth(.075f);c.drawLine(.95f,-1.75f,.63f,-.01f,p);c.drawLine(.95f,-1.75f,1.43f,-.01f,p);
                        p.setColor(0xff754f3a);c.drawRoundRect(.62f,-1.88f,1.43f,-.65f,.05f,.05f,p);
                        p.setColor(0xfffff4d0);c.drawRect(.66f,-1.83f,1.39f,-.70f,p);
                        p.setColor(0xff68c9e8);c.drawRect(.68f,-1.78f,1.37f,-1.23f,p);
                        p.setColor(0xff77c88d);c.drawRoundRect(.68f,-1.29f,1.37f,-.72f,.03f,.03f,p);
                        if(t>.28f){p.setColor(0xffffc654);c.drawCircle(1.21f,-1.62f,.12f,p);}
                        if(t>.56f){p.setColor(0xffb26a39);c.drawRect(.78f,-1.15f,.85f,-.80f,p);p.setColor(0xff368b70);c.drawCircle(.815f,-1.17f,.17f,p);}
                    }else{
                        p.setColor(0xffb88a56);p.setStrokeWidth(.041f);c.drawLine(.53f,-1.05f,.84f,-1.30f+(float)Math.sin(t*25)*.15f,p);
                    }
                    break;
                case KITE:
                    if(!front){
                        float kiteX=.93f+(float)Math.sin(t*13)*.22f;
                        p.setColor(0xffb8d2dc);p.setStrokeWidth(.026f);c.drawLine(.56f,-1.12f,kiteX,-2.55f,p);
                        Path diamond=new Path();diamond.moveTo(kiteX,-2.96f);diamond.lineTo(kiteX+.29f,-2.62f);diamond.lineTo(kiteX,-2.20f);diamond.lineTo(kiteX-.29f,-2.62f);diamond.close();
                        p.setColor(0xffe96780);c.drawPath(diamond,p);p.setColor(0xffffca65);p.setStrokeWidth(.044f);c.drawLine(kiteX,-2.92f,kiteX,-2.27f,p);
                        p.setColor(0xff6ee0d1);c.drawLine(kiteX,-2.20f,kiteX+.12f,-1.95f,p);c.drawLine(kiteX+.12f,-1.95f,kiteX+.02f,-1.76f,p);
                    }
                    break;
                case WAVE:
                    if(front){
                        star(c,p,-.80f,-2.0f,.15f,0xffffba67);star(c,p,.88f,-2.31f,.12f,0xff69dfcc);
                        star(c,p,1.12f,-1.77f,.09f,0xffff88a8);
                    }
                    break;
                case BIKE:
                    if(!front){
                        for(float xx:new float[]{-.86f,.86f}){
                            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.095f);p.setColor(0xff263848);c.drawCircle(xx,-.36f,.33f,p);
                            p.setStrokeWidth(.034f);p.setColor(0xffafdfde);c.drawCircle(xx,-.36f,.27f,p);
                            float a=t*24;
                            for(int i=0;i<3;i++){float angle=a+i*2.0944f;c.drawLine(xx-.26f*(float)Math.cos(angle),-.36f-.26f*(float)Math.sin(angle),xx+.26f*(float)Math.cos(angle),-.36f+.26f*(float)Math.sin(angle),p);}
                            p.setStyle(Paint.Style.FILL);
                        }
                        c.save();c.scale(motion.rocketDirection,1);
                        p.setColor(0xffe95e45);p.setStrokeWidth(.088f);
                        c.drawLine(-.86f,-.36f,-.25f,-.96f,p);c.drawLine(-.25f,-.96f,.08f,-.36f,p);c.drawLine(.08f,-.36f,-.86f,-.36f,p);
                        c.drawLine(-.25f,-.96f,.54f,-.91f,p);c.drawLine(.54f,-.91f,.08f,-.36f,p);c.drawLine(.54f,-.91f,.86f,-.36f,p);
                        p.setColor(0xff513b3d);p.setStrokeWidth(.12f);c.drawLine(-.45f,-1.03f,-.08f,-1.03f,p);
                        p.setColor(0xff528f9a);p.setStrokeWidth(.055f);c.drawLine(.53f,-.91f,.46f,-1.24f,p);c.drawLine(.46f,-1.24f,.72f,-1.24f,p);
                        c.restore();
                    } else {
                        p.setColor(0xffffbf58);float a=t*24;
                        c.drawCircle(.08f+.16f*(float)Math.sin(a),-.36f+.16f*(float)Math.cos(a),.045f,p);
                    }
                    break;
                case BALLOON:
                    if(!front){
                        p.setColor(0xffa14c51);c.drawOval(-.69f,-3.04f,.69f,-1.88f,p);
                        p.setColor(0xfff39758);c.drawOval(-.64f,-3.00f,.64f,-1.94f,p);
                        p.setColor(0xffffd66b);c.drawOval(-.39f,-2.99f,.39f,-1.95f,p);
                        p.setColor(0xfff8a5ba);c.drawOval(-.12f,-2.98f,.12f,-1.96f,p);
                        p.setColor(0xff825338);p.setStrokeWidth(.038f);c.drawLine(-.43f,-2.03f,-.42f,-.60f,p);c.drawLine(.43f,-2.03f,.42f,-.60f,p);
                        p.setColor(0xff8f5c35);c.drawRoundRect(-.47f,-.63f,.47f,-.04f,.075f,.075f,p);
                    }else{
                        p.setColor(0xffb67d45);c.drawRoundRect(-.46f,-.58f,.46f,-.04f,.07f,.07f,p);
                        p.setColor(0xffefbd78);c.drawRoundRect(-.43f,-.57f,.43f,-.46f,.04f,.04f,p);
                        p.setStrokeWidth(.022f);p.setColor(0xff8d613c);
                        for(int i=0;i<5;i++){float xx=-.32f+i*.16f;c.drawLine(xx,-.42f,xx,-.10f,p);}
                    }
                    break;
                default:break;
            }
            c.restoreToCount(layer);
        }
        private void drawSpeech(Canvas c){
            if(prefs==null||!prefs.getBoolean("bubblespeech",true)||SystemClock.uptimeMillis()>speechUntil||speech.isEmpty())return;
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(dp(11));p.setTypeface(Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD));
            String msg=speech;
            while(p.measureText(msg)>getWidth()-dp(18)&&msg.length()>4)msg=msg.substring(0,msg.length()-2)+"…";
            float w=Math.min(getWidth()-dp(4),p.measureText(msg)+dp(14));
            p.setColor(0xff29384c);c.drawRoundRect((getWidth()-w)/2,dp(3),(getWidth()+w)/2,dp(26),dp(10),dp(10),p);
            p.setColor(0xfffff2d5);p.setTextAlign(Paint.Align.CENTER);c.drawText(msg,getWidth()/2f,dp(18),p);
        }
        @Override protected void onDraw(Canvas c){
            scale=getWidth()/3.6f;ox=getWidth()/2f;oy=getHeight()*.86f;
            boolean dancing=motion.activity==MotionController.Activity.DANCE;
            boolean napping=motion.activity==MotionController.Activity.NAP;
            float dance=dancing?(float)Math.sin(motion.miniProgress*Math.PI*8)*motion.mini:0;
            sway=dance*scale*.10f;
            sin=(float)Math.sin(motion.heading);cos=(float)Math.cos(motion.heading);
            parts.clear();
            float jumpPose=Math.min(1,motion.lift/.70f);
            float cycle=(float)Math.sin(motion.miniProgress*24);
            float step=(float)Math.sin(motion.phase)*motion.gait+dance*.55f;
            if(motion.activity==MotionController.Activity.BIKE)step=cycle*.88f*motion.riding;
            for(int side:new int[]{-1,1}){
                float k=step*side;
                float pose=Math.max(Math.max(motion.seated,motion.riding),jumpPose*.65f+motion.landing*.25f);
                float foot=.13f+Math.max(0,k)*.17f+.38f*motion.seated+.03f*motion.riding+.21f*jumpPose+.08f*motion.landing;
                float hipX=side*(.23f+.16f*motion.riding);
                float footZ=k*.43f*(1-pose)+.43f*pose;
                if(pose>.001f){
                    float kneeY=.33f+.28f*pose;
                    limb(hipX,.65f,0,hipX,kneeY,.31f*pose,.12f,DARK_FUR);
                    limb(hipX,kneeY,.31f*pose,hipX,foot,footZ,.12f,DARK_FUR);
                }else limb(hipX,.65f,0,hipX,foot,footZ,.12f,DARK_FUR);
                ball(hipX,foot,footZ+.1f,.19f,.105f,DARK_FUR);
                float gesture=(dancing?(.38f+side*dance*.32f)*motion.mini:0)+jumpPose*.55f;
                if(side==1&&(motion.activity==MotionController.Activity.BUBBLES||motion.activity==MotionController.Activity.TELESCOPE||motion.activity==MotionController.Activity.PRESENT||motion.activity==MotionController.Activity.ACORN||motion.activity==MotionController.Activity.FISH||motion.activity==MotionController.Activity.UMBRELLA||motion.activity==MotionController.Activity.PAINT||motion.activity==MotionController.Activity.KITE))
                    gesture=.42f*motion.mini;
                if(motion.activity==MotionController.Activity.WAVE&&side==1)gesture=(.51f+.20f*(float)Math.sin(motion.miniProgress*35))*motion.mini;
                if(motion.activity==MotionController.Activity.DRUM)gesture=(.2f+.17f*(float)Math.sin(motion.miniProgress*31+side))*motion.mini;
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
            if(motion.rocket<.001f || motion.flame<.001f){
                float shadowScale=1-jumpPose*.32f;
                paint.setColor(0x230b111d);c.drawOval(ox-scale*.77f*shadowScale,oy-scale*.055f,ox+scale*.77f*shadowScale,oy+scale*.17f,paint);
                paint.setColor(0x4a0b111d);c.drawOval(ox-scale*.55f*shadowScale,oy,ox+scale*.55f*shadowScale,oy+scale*.10f,paint);
            }
            chairBack(c);
            rocketCraft(c);
            miniProps(c,false);
            parts.sort(Comparator.comparingDouble(this::depth));
            for(Part part:parts) drawPart(c,part);
            chairFront(c);rocketSeatFront(c);miniProps(c,true);
            drawSpeech(c);
            paint.setShader(null);
        }
    }
}

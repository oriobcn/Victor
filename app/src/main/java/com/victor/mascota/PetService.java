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
        size=fitSize(safeBounds());
        loadBrain();
        motion.setQuiet(prefs.getBoolean("quiet",false));
        try {
            pet = new PetView(this,motion,this);
            petParams = params(size, size, 0);
            pet.setOnClickListener(v->{if(!motion.manual&&motion.activity==MotionController.Activity.NONE)motion.requestActivity(MotionController.Activity.WAVE);});
            petParams.alpha=1f;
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

    static int preferredSizeDp(SharedPreferences prefs){
        if(prefs.contains("size_v09"))return prefs.getInt("size_v09",248);
        int old=prefs.getInt("size",178);return old==140?188:old==210?288:248;
    }
    private int fitSize(Rect b){
        return Math.max(dp(90),Math.min(dp(preferredSizeDp(prefs)),Math.min(b.width(),b.height())-dp(32)));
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
            joystickParams = params(dp(132), dp(66), 0);
            wm.addView(joystick, joystickParams);

            jumpButton = controlButton("Saltar");
            jumpButton.setContentDescription("Hacer un salto");
            jumpParams = params(dp(88), dp(48), 0);
            PressAction.bind(jumpButton, () -> motion.jump());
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
        // Only the transparent canvas and the contact shadow are translucent.
        // On the portal transition the squirrel is either visible at full
        // opacity or hidden, never faded.
        float petOpacity=motion.petVisible>.5f?1f:0f;
        if(motion.doorAlpha<=.001f){
            if(doorView!=null){remove(doorView);doorView=null;}
            return petOpacity;
        }
        if(doorView==null){
            doorView=new DoorView();doorParams=params(dp(100),dp(146),0);
            doorParams.alpha=0;wm.addView(doorView,doorParams);
        }
        doorParams.x=b.left+Math.round(motion.doorX*aw)+(size-doorParams.width)/2;
        doorParams.y=b.top+Math.round(motion.doorY*ah)+size-doorParams.height;
        doorParams.alpha=motion.doorAlpha;
        wm.updateViewLayout(doorView,doorParams);doorView.invalidate();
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
                }
                Rect b = safeBounds();
                int preferred=fitSize(b);
                if(preferred!=size){size=preferred;petParams.width=petParams.height=size;}
                if (!lastBounds.equals(b)) placeControls(b);
                final int aw = Math.max(1, b.width() - size);
                final int ah = Math.max(1, b.height() - size);
                motion.tick(dt, aw, ah, getResources().getDisplayMetrics().density,size/3.6f);
                if(motion.activity!=observed){
                    observed=motion.activity;
                    if(observed!=MotionController.Activity.NONE){brain.observe(observed);saveBrain();if(brain.total%3==0&&SystemClock.uptimeMillis()>speechUntil)say(brain.announce(observed),false);}
                }
                petParams.x = b.left + Math.round(motion.x * aw);
                petParams.y = b.top + Math.round(motion.y * ah);
                petParams.alpha=syncDoor(b,aw,ah);
                pet.setVisibility(petParams.alpha<=.001f?View.INVISIBLE:View.VISIBLE);
                wm.updateViewLayout(pet, petParams);
                pet.invalidate();
                long frameBudget=motion.gait>0||motion.activity!=MotionController.Activity.NONE||motion.manual?16:33;
                handler.postDelayed(this, Math.max(1,frameBudget-(SystemClock.uptimeMillis()-now)));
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
            setContentDescription("Joystick horizontal: izquierda y derecha");
            setClickable(true);
        }
        void reset() {
            pointer = -1; vx = vy = 0;
            motion.setInput(0, 0);
            invalidate();
        }
        private void steer(float x, float y) {
            float radius=Math.max(1,getWidth()*.30f);
            vx=Math.max(-1,Math.min(1,(x-getWidth()/2f)/radius));vy=0;
            motion.setInput(Math.abs(vx)<.13f?0:vx,0);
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
            float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2,r=h*.25f;
            p.setStyle(Paint.Style.FILL);p.setColor(0xe3222b3b);
            c.drawRoundRect(dp(4),dp(4),w-dp(4),h-dp(4),cy,cy,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.2f));p.setColor(0x99ffffff);
            c.drawRoundRect(dp(4),dp(4),w-dp(4),h-dp(4),cy,cy,p);
            p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xffc4cedc);
            c.drawLine(w*.17f,cy,w*.23f,cy-h*.12f,p);c.drawLine(w*.17f,cy,w*.23f,cy+h*.12f,p);
            c.drawLine(w*.83f,cy,w*.77f,cy-h*.12f,p);c.drawLine(w*.83f,cy,w*.77f,cy+h*.12f,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xffe6edf7);
            c.drawCircle(cx+vx*w*.265f,cy,r,p);
        }
    }

    /** Colorful projected mascot; all contours are drawn at native screen resolution. */
    static final class PetView extends View {
        private static final int FUR = 0xffe98a40;
        private static final int DARK_FUR = 0xffb66532;
        private static final int CREAM = 0xffffeac9;
        private static final int INNER_EAR = 0xffe99c82;
        private static final int EYE = 0xff2e1d18;
        private static final int SCARF = 0xff14b6ae;
        private static final int OUTLINE = 0xff955022;
        private static final int BASIC=0, EAR=1, BELLY=2, HEAD=3, INNER=4;
        private Shader coatShader,creamShader;
        private final Path skinPath=new Path(),shapePath=new Path();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        final ArrayList<Part> parts = new ArrayList<>();
        private float sin, cos, scale, ox, oy, sway, bob, breath, lean, edgeShiftX, edgeShiftY,floorVisualOffset;
        private final float[][] grips=new float[2][3], feet=new float[2][3];
        private final MotionController motion;
        private final PetService owner;
        float externalAirPose,rim,handLevel,fall,inertia,balance;
        private float easeRim(float start,float end){
            float v=Math.max(0,Math.min(1,(rim-start)/(end-start)));
            return v*v*(3-2*v);
        }
        PetView(Context context,MotionController motion,PetService owner) { super(context);this.motion=motion;this.owner=owner; }
        private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
        final class Part {
            float x,y,z, r,ry, ex,ey,ez,mx,my,mz,endRadius;
            int color,shape;
            boolean capsule, line, chain;
            Part(float a,float b,float d,float e,float f,int g,boolean edge){
                x=a;y=b;z=d;r=e;ry=f;color=g;line=edge;
            }
        }
        void ball(float x,float y,float z,float r,float ry,int col){
            parts.add(new Part(x,y,z,r,ry,col,true));
        }
        void shapedBall(float x,float y,float z,float r,float ry,int col,int shape){
            Part part=new Part(x,y,z,r,ry,col,true);part.shape=shape;parts.add(part);
        }
        void detail(float x,float y,float z,float r,float ry,int col){
            parts.add(new Part(x,y,z,r,ry,col,false));
        }
        void limb(float x,float y,float z,float a,float b,float d,float r,int col){
            Part part = new Part(x,y,z,r,r,col,true);
            part.capsule=true;part.ex=a;part.ey=b;part.ez=d;
            parts.add(part);
        }
        void limbChain(float x,float y,float z,float mx,float my,float mz,float ex,float ey,float ez,float r,float endR){
            Part part=new Part(x,y,z,r,r,FUR,true);
            part.capsule=true;part.chain=true;part.mx=mx;part.my=my;part.mz=mz;part.ex=ex;part.ey=ey;part.ez=ez;part.endRadius=endR;
            parts.add(part);
        }
        float depth(float x,float z){ return -x*sin+z*cos; }
        float depth(Part p){
            if(p.chain)return (depth(p.x,p.z)+2*depth(p.mx,p.mz)+depth(p.ex,p.ez))*.25f;
            if (p.capsule) return (depth(p.x,p.z)+depth(p.ex,p.ez))*.5f;
            return depth(p.x,p.z);
        }
        float sx(float x,float z){
            float d=depth(x,z);
            return ox+sway+(x*cos+z*sin)*scale*(1+d*.08f);
        }
        float sy(float x,float y,float z){
            float d=depth(x,z), s=scale*(1+d*.08f);
            float rideHeight=motion.activity==MotionController.Activity.SKATE||motion.activity==MotionController.Activity.SCOOTER?.12f:
                motion.activity==MotionController.Activity.BIKE?.25f:
                motion.activity==MotionController.Activity.BALLOON?-.08f:-.15f;
            return oy-(y*(1-motion.landing*.10f+breath*Math.min(1,y/.58f))+bob*Math.min(1,Math.max(0,(y-.12f)/.46f))+motion.lift+motion.riding*rideHeight-motion.seated*.40f)*s+d*s*.22f;
        }
        int tint(int color,float amount){
            int r=Color.red(color),g=Color.green(color),b=Color.blue(color);
            if(amount>0){r=Math.round(r+(255-r)*amount);g=Math.round(g+(255-g)*amount);b=Math.round(b+(255-b)*amount);}
            else{float k=1+amount;r=Math.round(r*k);g=Math.round(g*k);b=Math.round(b*k);}
            return Color.rgb(r,g,b);
        }
        private final float[] chainX=new float[17],chainY=new float[17],chainR=new float[17],chainNX=new float[17],chainNY=new float[17];
        private void curvedLimb(Part p,Path out,float r,float cx,float cy,float ex,float ey){
            float jx=partX(p.mx,p.my,p.mz),jy=sy(p.mx,p.my,p.mz);
            float er=p.endRadius*scale*(1+depth(p)*.08f);
            // Quadratic sweep through the actual joint with a rounded elbow
            // and progressively tapered wrist/ankle. The whole limb is one path.
            for(int i=0;i<17;i++){
                float t=i/16f,u=1-t;
                float bx=2*jx-(cx+ex)*.5f,by=2*jy-(cy+ey)*.5f;
                chainX[i]=u*u*cx+2*u*t*bx+t*t*ex;
                chainY[i]=u*u*cy+2*u*t*by+t*t*ey;
                chainR[i]=r+(er-r)*t;
            }
            for(int i=0;i<17;i++){
                int a=Math.max(0,i-1),b=Math.min(16,i+1);
                float dx=chainX[b]-chainX[a],dy=chainY[b]-chainY[a],len=Math.max(.001f,(float)Math.hypot(dx,dy));
                chainNX[i]=-dy/len*chainR[i];chainNY[i]=dx/len*chainR[i];
            }
            out.moveTo(chainX[0]-chainNX[0],chainY[0]-chainNY[0]);
            for(int i=1;i<17;i++)out.lineTo(chainX[i]-chainNX[i],chainY[i]-chainNY[i]);
            for(int i=16;i>=0;i--)out.lineTo(chainX[i]+chainNX[i],chainY[i]+chainNY[i]);
            out.close();out.addCircle(cx,cy,r,Path.Direction.CW);out.addCircle(ex,ey,er,Path.Direction.CW);
        }
        private boolean fur(Part p){return p.capsule||p.color==FUR||p.color==DARK_FUR;}
        private float partX(float x,float y,float z){return sx(x,z)+lean*(y-.65f)*scale;}
        private void pathFor(Part p,Path out){
            out.reset();
            float s=scale*(1+depth(p)*.08f);
            float cx=partX(p.x,p.y,p.z),cy=sy(p.x,p.y,p.z);
            float rx=p.r*s,ry=p.ry*s;
            if(p.capsule){
                float ex=partX(p.ex,p.ey,p.ez),ey=sy(p.ex,p.ey,p.ez);
                if(p.chain){curvedLimb(p,out,rx,cx,cy,ex,ey);return;}
                float dx=ex-cx,dy=ey-cy,l=(float)Math.hypot(dx,dy);
                if(l<.001f){out.addCircle(cx,cy,rx,Path.Direction.CW);return;}
                float nx=-dy/l*rx,ny=dx/l*rx;
                out.moveTo(cx-nx,cy-ny);out.lineTo(ex-nx,ey-ny);out.lineTo(ex+nx,ey+ny);out.lineTo(cx+nx,cy+ny);out.close();
                out.addCircle(cx,cy,rx,Path.Direction.CW);out.addCircle(ex,ey,rx,Path.Direction.CW);
            }else if(p.shape==HEAD){
                out.moveTo(cx,cy-ry);
                out.cubicTo(cx+rx*.83f,cy-ry*.98f,cx+rx*.98f,cy-ry*.4f,cx+rx,cy+ry*.02f);
                out.cubicTo(cx+rx*1.07f,cy+ry*.53f,cx+rx*.63f,cy+ry*.98f,cx,cy+ry);
                out.cubicTo(cx-rx*.63f,cy+ry*.98f,cx-rx*1.07f,cy+ry*.53f,cx-rx,cy+ry*.02f);
                out.cubicTo(cx-rx*.98f,cy-ry*.4f,cx-rx*.83f,cy-ry*.98f,cx,cy-ry);out.close();
            }else if(p.shape==EAR||p.shape==INNER){
                float tilt=p.x<0?-1:1;
                float top=cx+tilt*rx*.30f;
                out.moveTo(top,cy-ry);out.cubicTo(cx+rx*.7f,cy-ry*1.02f,cx+rx,cy-ry*.35f,cx+rx*.9f,cy+ry*.28f);
                out.cubicTo(cx+rx*.75f,cy+ry*.96f,cx-rx*.60f,cy+ry*1.05f,cx-rx*.84f,cy+ry*.31f);
                out.cubicTo(cx-rx,cy-ry*.32f,top-rx*.68f,cy-ry*1.02f,top,cy-ry);out.close();
            }else if(p.shape==BELLY){
                out.moveTo(cx,cy-ry);
                out.cubicTo(cx+rx*.65f,cy-ry*.92f,cx+rx,cy-ry*.12f,cx+rx,cy+ry*.30f);
                out.cubicTo(cx+rx,cy+ry*1.17f,cx-rx,cy+ry*1.17f,cx-rx,cy+ry*.30f);
                out.cubicTo(cx-rx,cy-ry*.12f,cx-rx*.65f,cy-ry*.92f,cx,cy-ry);out.close();
            }else out.addOval(cx-rx,cy-ry,cx+rx,cy+ry,Path.Direction.CW);
        }
        private final RectF visualBox=new RectF();
        private void anchorSideWalls(){
            if(!motion.onFloor()||motion.activity!=MotionController.Activity.NONE)return;
            float left=Float.MAX_VALUE,right=-Float.MAX_VALUE;
            for(Part part:parts){
                pathFor(part,shapePath);shapePath.computeBounds(visualBox,true);
                left=Math.min(left,visualBox.left);right=Math.max(right,visualBox.right);
            }
            tailPath.computeBounds(visualBox,true);
            left=Math.min(left,visualBox.left);right=Math.max(right,visualBox.right);
            float margin=dp(1), room=getWidth()-margin*2;
            if(right-left>room)return;
            float weight=motion.x<.5f?Math.max(0,1-motion.x*7):Math.max(0,1-(1-motion.x)*7);
            float push=motion.x<.5f?(margin-left)*weight:(getWidth()-margin-right)*weight;
            // Keep the entire soft silhouette inside the wall, including
            // the tail while turning to face the opposite direction.
            push=Math.max(margin-left,Math.min(getWidth()-margin-right,push));
            ox+=push;
            if(Math.abs(push)>.001f)buildTail();
        }
        private void prepareCoat(){
            coatShader=new LinearGradient(ox-scale*.7f,oy-scale*2.55f,ox+scale*.65f,oy+scale*.20f,
                owner==null?new int[]{0xff77716b,0xff44413f,0xff272627,0xff141316}:new int[]{0xffffc37f,0xfff0a15b,0xffdf7c37,0xffba5427},
                new float[]{0,.34f,.69f,1},Shader.TileMode.CLAMP);
            creamShader=new LinearGradient(ox-scale*.25f,oy-scale*2.05f,ox+scale*.23f,oy-scale*.16f,
                new int[]{0xfffff4de,0xffffe5b9,0xffedc28a},null,Shader.TileMode.CLAMP);
        }
        // Union the base geometry first. Antialiasing can never uncover the
        // wallpaper at a joint, and the outline exists only at the silhouette.
        private void drawSkin(Canvas c){
            skinPath.reset();
            for(Part part:parts){
                if(!part.line)continue;
                pathFor(part,shapePath);skinPath.op(shapePath,Path.Op.UNION);
            }
            skinPath.op(tailPath,Path.Op.UNION);
            paint.setShader(null);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(.9f,dp(.65f)));paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(owner==null?0xff1a1514:0xffa45a2e);c.drawPath(skinPath,paint);
            paint.setStyle(Paint.Style.FILL);paint.setShader(coatShader);
            c.drawPath(skinPath,paint);paint.setShader(null);
        }
        private void softTone(Canvas c,Path shape,float cx,float cy,float radius,int color){
            if(radius<1)return;
            // Composite soft lighting OVER opaque fur, never transparency
            // against the wallpaper. Its edge falls to zero before the joint.
            paint.setShader(new RadialGradient(cx,cy,radius,new int[]{color,color&0x00ffffff},null,Shader.TileMode.CLAMP));
            c.drawPath(shape,paint);paint.setShader(null);
        }
        void drawPart(Canvas c,Part p){
            float d=depth(p),s=scale*(1+d*.08f);
            float cx=partX(p.x,p.y,p.z),cy=sy(p.x,p.y,p.z);
            pathFor(p,shapePath);
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);
            if(fur(p)){
                // Exactly the same world-space coat gradient across all
                // shoulders, wrists, knees, hips and ears.
                paint.setShader(coatShader);c.drawPath(shapePath,paint);paint.setShader(null);
                if(p.capsule){
                    float mx=(cx+partX(p.ex,p.ey,p.ez))*.5f,my=(cy+sy(p.ex,p.ey,p.ez))*.5f;
                    softTone(c,shapePath,mx,my,p.r*s*1.2f,d<0?0x16a24e28:0x18ffcf91);
                }else if(p.color==DARK_FUR){
                    softTone(c,shapePath,cx,cy,p.r*s*1.20f,0x55a55325);
                }else{
                    float r=Math.min(p.r,p.ry)*s;
                    softTone(c,shapePath,cx-r*.17f,cy-r*.22f,r*.93f,0x36fff0c1);
                }
            }else if(p.line&&p.color==CREAM){
                paint.setShader(creamShader);c.drawPath(shapePath,paint);
            }else if(p.line){
                float ry=p.ry*s;
                paint.setShader(new LinearGradient(cx,cy-ry,cx,cy+ry,
                    new int[]{tint(p.color,.14f),p.color,tint(p.color,-.09f)},null,Shader.TileMode.CLAMP));
                c.drawPath(shapePath,paint);
            }else{
                paint.setColor(p.color);c.drawPath(shapePath,paint);
            }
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
        // A shared 3-D projection for character AND vehicle geometry: local +Z is
        // forward. Wheels, frames, hulls, handlebars, seats and basket rotate with
        // exactly the same sin/cos used by the articulated body.
        private final Paint vp=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        private final Path vpath=new Path();
        private float worldX(float x,float z){
            float d=depth(x,z);return ox+(x*cos+z*sin)*scale*(1+d*.08f);
        }
        private float worldY(float x,float y,float z){
            float d=depth(x,z),s=scale*(1+d*.08f);return oy-y*s+d*s*.22f;
        }
        private final class DrawUnit{
            final float z;final Runnable render;
            DrawUnit(float z,Runnable render){this.z=z;this.render=render;}
        }
        private final ArrayList<DrawUnit> drawUnits=new ArrayList<>();
        private boolean queueVehicle;
        private float vehicleOpacity=1;
        private float orderDepth(float x,float y,float z){return depth(x,z)+y*.055f;}
        private void vehicleUnit(Canvas c,float z,Runnable render){
            final int alpha=Math.round(255*vehicleOpacity);
            if(alpha<=0)return;
            drawUnits.add(new DrawUnit(z,()->{
                if(alpha==255){render.run();return;}
                int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),alpha);
                render.run();c.restoreToCount(layer);
            }));
        }
        private void renderRider(Canvas c,boolean rocket){
            drawUnits.clear();queueVehicle=true;vehicleOpacity=rocket?motion.rocket:motion.mini;
            if(rocket){rocketCraft(c);rocketSeatFront(c);}
            else if(motion.activity==MotionController.Activity.BIKE)bicycle(c);
            else deck(c,motion.activity==MotionController.Activity.SCOOTER);
            queueVehicle=false;
            drawUnits.add(new DrawUnit(orderDepth(0,1.3f,-.85f),()->drawTail(c)));
            for(Part part:parts){
                float y=part.capsule?(part.y+part.ey)*.5f:part.y;
                float z=depth(part)+y*.055f;
                drawUnits.add(new DrawUnit(z,()->drawPart(c,part)));
            }
            drawUnits.sort(Comparator.comparingDouble(unit->unit.z));
            for(DrawUnit unit:drawUnits)unit.render.run();
            drawUnits.clear();
        }
        private void dot3(Canvas c,int color,float x,float y,float z,float r){
            if(queueVehicle){vehicleUnit(c,orderDepth(x,y,z),()->dot3(c,color,x,y,z,r));return;}
            vp.setShader(null);vp.setStyle(Paint.Style.FILL);vp.setColor(color);
            c.drawCircle(worldX(x,z),worldY(x,y,z),scale*r,vp);
        }
        private void poly3(Canvas c,int color,float... pts){
            if(queueVehicle){
                float z=0;for(int i=0;i<pts.length;i+=3)z+=orderDepth(pts[i],pts[i+1],pts[i+2]);
                vehicleUnit(c,z/(pts.length/3),()->poly3(c,color,pts));return;
            }
            vpath.reset();
            for(int i=0;i<pts.length;i+=3){
                float xx=worldX(pts[i],pts[i+2]),yy=worldY(pts[i],pts[i+1],pts[i+2]);
                if(i==0)vpath.moveTo(xx,yy);else vpath.lineTo(xx,yy);
            }
            vpath.close();vp.setShader(null);vp.setStyle(Paint.Style.FILL);vp.setColor(color);c.drawPath(vpath,vp);
            // Overlap the antialiased boundary of adjacent solid mesh faces.
            // No wallpaper should show through a tessellated hull.
            vp.setStyle(Paint.Style.STROKE);vp.setStrokeWidth(Math.max(1.05f,scale*.012f));vp.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(vpath,vp);vp.setStyle(Paint.Style.FILL);
        }
        private void line3(Canvas c,int color,float thickness,float x1,float y1,float z1,float x2,float y2,float z2){
            if(queueVehicle){vehicleUnit(c,(orderDepth(x1,y1,z1)+orderDepth(x2,y2,z2))*.5f,()->line3(c,color,thickness,x1,y1,z1,x2,y2,z2));return;}
            vp.setShader(null);vp.setStyle(Paint.Style.STROKE);vp.setStrokeWidth(thickness*scale);
            vp.setStrokeCap(Paint.Cap.ROUND);vp.setColor(color);
            c.drawLine(worldX(x1,z1),worldY(x1,y1,z1),worldX(x2,z2),worldY(x2,y2,z2),vp);
            vp.setStyle(Paint.Style.FILL);
        }
        private void tube3(Canvas c,int color,float thickness,float x1,float y1,float z1,float x2,float y2,float z2){
            if(queueVehicle){vehicleUnit(c,(orderDepth(x1,y1,z1)+orderDepth(x2,y2,z2))*.5f,()->tube3(c,color,thickness,x1,y1,z1,x2,y2,z2));return;}
            line3(c,0xff343241,thickness+.035f,x1,y1,z1,x2,y2,z2);
            line3(c,color,thickness,x1,y1,z1,x2,y2,z2);
        }
        private void wheel(Canvas c,float x,float y,float z,float r,float angle){
            if(queueVehicle){vehicleUnit(c,orderDepth(x,y,z),()->wheel(c,x,y,z,r,angle));return;}
            vpath.reset();
            for(int i=0;i<=28;i++){
                double a=i*Math.PI*2/28;
                float yy=y+r*(float)Math.sin(a),zz=z+r*(float)Math.cos(a);
                float px=worldX(x,zz),py=worldY(x,yy,zz);
                if(i==0)vpath.moveTo(px,py);else vpath.lineTo(px,py);
            }
            vpath.close();vp.setShader(null);vp.setStyle(Paint.Style.STROKE);
            vp.setStrokeWidth(scale*.105f);vp.setColor(0xff263141);c.drawPath(vpath,vp);
            vp.setStrokeWidth(scale*.035f);vp.setColor(0xff96c2ce);c.drawPath(vpath,vp);
            vp.setStyle(Paint.Style.FILL);
            for(int i=0;i<3;i++){
                float a=angle+i*2.0944f;
                line3(c,0xffa4c4cb,.022f,x,y+r*.82f*(float)Math.sin(a),z+r*.82f*(float)Math.cos(a),
                      x,y-r*.82f*(float)Math.sin(a),z-r*.82f*(float)Math.cos(a));
            }
            vp.setColor(0xffffb95b);c.drawCircle(worldX(x,z),worldY(x,y,z),scale*.055f,vp);
        }
        private void horizontalDisc(Canvas c,int color,float y,float cx,float cz,float rx,float rz){
            float[] pts=new float[20*3];
            for(int i=0;i<20;i++){double a=i*Math.PI*2/20;pts[3*i]=cx+rx*(float)Math.cos(a);pts[3*i+1]=y;pts[3*i+2]=cz+rz*(float)Math.sin(a);}
            poly3(c,color,pts);
        }
        private final class Face{
            final float[] pts;final int color;final float d;
            Face(int color,float... pts){this.color=color;this.pts=pts;float sum=0;
                for(int i=0;i<pts.length;i+=3)sum+=depth(pts[i],pts[i+2])+.055f*pts[i+1];
                d=sum/(pts.length/3);}
        }
        private void hullUndercoat(Canvas c,ArrayList<Face> faces){
            Path solid=new Path(),piece=new Path();
            for(Face f:faces){
                piece.reset();
                for(int i=0;i<f.pts.length;i+=3){
                    float px=worldX(f.pts[i],f.pts[i+2]),py=worldY(f.pts[i],f.pts[i+1],f.pts[i+2]);
                    if(i==0)piece.moveTo(px,py);else piece.lineTo(px,py);
                }
                piece.close();solid.op(piece,Path.Op.UNION);
            }
            vp.setShader(null);vp.setStyle(Paint.Style.FILL);vp.setColor(0xffefd6a8);c.drawPath(solid,vp);
        }
        private void faces(Canvas c,ArrayList<Face> faces,boolean frontOnly){
            faces.sort(Comparator.comparingDouble(f->f.d));
            for(Face f:faces)if(!frontOnly||f.d>0)poly3(c,f.color,f.pts);
        }
        private void rocketCraft(Canvas c){
            if(motion.rocket<=.001f)return;
            int layer=queueVehicle?-1:c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.rocket));
            if(motion.flame>0){
                float len=.75f*motion.flame;
                poly3(c,0xffff732e,-.15f,.34f,-.97f,0,.37f,-.98f-len,.15f,.34f,-.97f);
                poly3(c,0xffffdc73,-.08f,.35f,-.97f,0,.37f,-1.00f-len*.66f,.08f,.35f,-.97f);
                poly3(c,0xffff9a43,0,.20f,-.97f,0,.36f,-.98f-len,0,.50f,-.97f);
            }
            for(int sign:new int[]{-1,1})
                poly3(c,sign*sin>0?0xffb03d48:0xffe9535a,sign*.15f,.32f,-.45f,sign*.60f,.10f,-1.03f,sign*.22f,.13f,-.93f);
            float[] zz={-1.10f,-.91f,-.55f,.42f,.80f,1.10f,1.32f};
            float[] rr={.12f,.25f,.34f,.34f,.28f,.17f,0};
            ArrayList<Face> mesh=new ArrayList<>();
            for(int i=0;i<zz.length-1;i++)for(int j=0;j<12;j++){
                double a=j*Math.PI/6,b=(j+1)*Math.PI/6;
                float ca=(float)Math.cos(a),sa=(float)Math.sin(a),cb=(float)Math.cos(b),sb=(float)Math.sin(b);
                // Remove the top of the centre ring to leave a real open cockpit.
                if(i==2&&sa>.40f&&sb>.40f)continue;
                int base=i>=4?0xffeb5360:i==0?0xff7c7b87:0xfff9dfad;
                float shade=.04f+.16f*(float)Math.sin((a+b)*.5);
                mesh.add(new Face(tint(base,shade),rr[i]*ca,.36f+rr[i]*sa,zz[i],
                    rr[i]*cb,.36f+rr[i]*sb,zz[i],rr[i+1]*cb,.36f+rr[i+1]*sb,zz[i+1],
                    rr[i+1]*ca,.36f+rr[i+1]*sa,zz[i+1]));
            }
            if(queueVehicle)vehicleUnit(c,-5,()->hullUndercoat(c,mesh));else hullUndercoat(c,mesh);
            faces(c,mesh,false);
            horizontalDisc(c,0xff7c4437,.69f,0,-.03f,.30f,.40f);
            horizontalDisc(c,0xff26394c,.70f,0,-.03f,.255f,.34f);
            horizontalDisc(c,0xff4a6371,.704f,0,-.11f,.19f,.24f);
            poly3(c,0xff45616c,-.24f,.45f,-.32f,.24f,.45f,-.32f,.21f,.91f,-.39f,-.21f,.91f,-.39f);
            // Instrument panel at the front of the open cockpit, shared body yaw.
            poly3(c,0xff326271,-.21f,.70f,.30f,.21f,.70f,.30f,.17f,.80f,.37f,-.17f,.80f,.37f);
            dot3(c,0xff6be2d7,0,.77f,.35f,.063f);
            if(layer!=-1)c.restoreToCount(layer);
        }
        private void rocketSeatFront(Canvas c){
            if(motion.rocket<=.001f||motion.riding<=.001f)return;
            int layer=queueVehicle?-1:c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.rocket*motion.riding));
            ArrayList<Face> rim=new ArrayList<>();
            for(int i=0;i<16;i++){
                double a=i*Math.PI/8,b=(i+1)*Math.PI/8;
                float xa=.31f*(float)Math.cos(a),za=.41f*(float)Math.sin(a)-.03f,xb=.31f*(float)Math.cos(b),zb=.41f*(float)Math.sin(b)-.03f;
                rim.add(new Face(0xffffd6a0,xa,.45f,za,xb,.45f,zb,xb,.69f,zb,xa,.69f,za));
            }
            faces(c,rim,!queueVehicle);if(layer!=-1)c.restoreToCount(layer);
        }
        private void deck(Canvas c,boolean scooter){
            float r=scooter?.20f:.29f;
            float z=scooter?.69f:.86f;
            poly3(c,0xff443244,-r,.13f,-z,r,.13f,-z,r,.13f,z,-r,.13f,z);
            poly3(c,scooter?0xff5bd4ba:0xffffb44c,-r,.20f,-z,r,.20f,-z,r,.20f,z,-r,.20f,z);
            for(int sx:new int[]{-1,1}){
                if(scooter&&sx==1)break;
                for(int sz:new int[]{-1,1})wheel(c,scooter?0:sx*.21f,.11f,sz*(scooter?.71f:.65f),scooter?.15f:.115f,motion.ridePhase);
            }
            if(scooter){
                tube3(c,0xff304c64,.075f,0,.21f,.68f,0,1.12f,.58f);
                tube3(c,0xff33485a,.065f,-.27f,1.13f,.58f,0,1.13f,.58f);
                tube3(c,0xff33485a,.065f,0,1.13f,.58f,.27f,1.13f,.58f);
                tube3(c,0xfff8a858,.085f,-.27f,1.13f,.58f,-.19f,1.13f,.58f);
                tube3(c,0xfff8a858,.085f,.19f,1.13f,.58f,.27f,1.13f,.58f);
            }
        }
        private void bicycle(Canvas c){
            if(depth(0,-.72f)>depth(0,.72f)){wheel(c,0,.34f,.72f,.33f,motion.ridePhase);wheel(c,0,.34f,-.72f,.33f,motion.ridePhase);}
            else{wheel(c,0,.34f,-.72f,.33f,motion.ridePhase);wheel(c,0,.34f,.72f,.33f,motion.ridePhase);}
            int coral=0xffe95e45;
            tube3(c,coral,.075f,0,.34f,-.72f,0,.91f,-.19f);
            tube3(c,coral,.075f,0,.91f,-.19f,0,.40f,.04f);
            tube3(c,coral,.075f,0,.40f,.04f,0,.34f,-.72f);
            tube3(c,coral,.075f,0,.91f,-.19f,0,.97f,.49f);
            tube3(c,coral,.075f,0,.97f,.49f,0,.40f,.04f);
            tube3(c,0xff435f75,.064f,0,.97f,.49f,0,.34f,.72f);
            tube3(c,0xff633f41,.13f,0,.98f,-.38f,0,.98f,.02f);
            tube3(c,0xff435f75,.056f,0,.97f,.49f,0,1.18f,.61f);
            tube3(c,0xff435f75,.056f,-.29f,1.18f,.61f,0,1.18f,.61f);
            tube3(c,0xff435f75,.056f,0,1.18f,.61f,.29f,1.18f,.61f);
            for(int side:new int[]{-1,1}){
                float a=motion.ridePhase*1.35f+(side==1?0:(float)Math.PI);
                float py=.40f+(float)Math.sin(a)*.18f,pz=.04f+(float)Math.cos(a)*.18f;
                tube3(c,0xff7c8797,.044f,side*.12f,.40f,.04f,side*.20f,py,pz);
                tube3(c,0xffe7a14d,.059f,side*.16f,py,pz,side*.28f,py,pz);
            }
        }
        private void basket(Canvas c,boolean front){
            float r=.43f,z=.40f,y0=.07f,y1=.61f;
            ArrayList<Face> q=new ArrayList<>();
            q.add(new Face(0xffb77d45,-r,y0,-z,r,y0,-z,r,y1,-z,-r,y1,-z));
            q.add(new Face(0xffcf9352,-r,y0,z,r,y0,z,r,y1,z,-r,y1,z));
            q.add(new Face(0xff8e5838,-r,y0,-z,-r,y0,z,-r,y1,z,-r,y1,-z));
            q.add(new Face(0xffd69a58,r,y0,-z,r,y0,z,r,y1,z,r,y1,-z));
            faces(c,q,front);
            if(!front){
                for(int x:new int[]{-1,1})for(int d:new int[]{-1,1})
                    line3(c,0xff926744,.032f,x*r,y1,d*z,x*.52f,2.0f,d*.46f);
            }
        }
        private void balloon(Canvas c,boolean front){
            if(!front){
                vp.setStyle(Paint.Style.FILL);
                float cx=ox,cy=oy-scale*2.51f;
                vp.setShader(new RadialGradient(cx-scale*.22f,cy-scale*.25f,scale*1.02f,
                    new int[]{0xffffd985,0xfff18c61,0xffb34757},null,Shader.TileMode.CLAMP));
                c.drawOval(cx-scale*.72f,cy-scale*.55f,cx+scale*.72f,cy+scale*.55f,vp);vp.setShader(null);
                vp.setColor(0xfffee19a);c.drawOval(cx-scale*.40f,cy-scale*.54f,cx+scale*.40f,cy+scale*.54f,vp);
                vp.setColor(0xffee8fa8);c.drawOval(cx-scale*.13f,cy-scale*.52f,cx+scale*.13f,cy+scale*.52f,vp);
                vp.setColor(0xff86544b);c.drawRoundRect(cx-scale*.17f,cy+scale*.49f,cx+scale*.17f,cy+scale*.59f,scale*.05f,scale*.05f,vp);
            }
            basket(c,front);
        }
        private void miniVehicle(Canvas c,boolean front){
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.mini));
            switch(motion.activity){
                case BIKE:if(!front)bicycle(c);else tube3(c,0xff435f75,.055f,-.29f,1.18f,.61f,.29f,1.18f,.61f);break;
                case SKATE:case SCOOTER:if(!front)deck(c,motion.activity==MotionController.Activity.SCOOTER);
                    else if(motion.activity==MotionController.Activity.SCOOTER)tube3(c,0xff33485a,.065f,-.27f,1.13f,.58f,.27f,1.13f,.58f);break;
                case BALLOON:balloon(c,front);break;
                default:break;
            }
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
            if(motion.isMiniRide()){miniVehicle(c,front);return;}
            int layer=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(255*motion.mini));
            c.translate(ox,oy);c.scale(scale,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStrokeCap(Paint.Cap.ROUND);
            float t=motion.miniProgress;
            switch(motion.activity){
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
                default:break;
            }
            c.restoreToCount(layer);
        }
        private void drawParachute(Canvas c,boolean front){
            float opened=motion.parachute;
            if(opened<=.001f)return;
            float span=scale*(.27f+opened*.99f);
            float top=oy-scale*(2.45f+.32f*opened);
            float bottom=top+scale*(.18f+.36f*opened);
            float drift=(float)Math.sin(motion.animationClock*1.9f)*scale*.09f*opened;
            float cx=ox+drift;
            if(!front){
                paint.setShader(null);paint.setStyle(Paint.Style.FILL);
                Path canopy=new Path();canopy.moveTo(cx-span,bottom);
                canopy.cubicTo(cx-span*.94f,top-scale*.20f,cx+span*.94f,top-scale*.20f,cx+span,bottom);
                for(int i=5;i>=0;i--){
                    float l=cx-span+2*span*i/6f;
                    canopy.quadTo(l+span/6f,bottom-scale*.11f,l,bottom);
                }
                canopy.close();
                paint.setShader(new LinearGradient(cx,top,cx,bottom,0xffffda8b,0xffe9594e,Shader.TileMode.CLAMP));
                c.drawPath(canopy,paint);paint.setShader(null);
                int save=c.save();c.clipPath(canopy);
                for(int i=0;i<6;i++){
                    if(i%2==0){
                        paint.setColor(0xfffcebc1);
                        Path stripe=new Path();float a=cx-span+2*span*i/6f,b=cx-span+2*span*(i+1)/6f;
                        stripe.moveTo(cx,top-scale*.19f);stripe.lineTo(b,bottom+scale*.1f);stripe.lineTo(a,bottom+scale*.1f);stripe.close();c.drawPath(stripe,paint);
                    }
                }
                c.restoreToCount(save);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,dp(1)));paint.setColor(0xff79443c);c.drawPath(canopy,paint);
                paint.setStyle(Paint.Style.FILL);
            }
            {
                paint.setStrokeWidth(Math.max(1,dp(1.05f)));paint.setColor(0xff695447);
                for(int sign:new int[]{-1,1}){
                    float[] grip=grips[sign<0?0:1];
                    if(front!=(depth(grip[0],grip[2])>=0))continue;
                    float anchor=sign*(cos<0?-1:1);
                    float hx=partX(grip[0],grip[1],grip[2]),hy=sy(grip[0],grip[1],grip[2]);
                    c.drawLine(cx+anchor*span,bottom,hx,hy,paint);
                    c.drawLine(cx+anchor*span*.42f,bottom-scale*.035f,hx,hy,paint);
                    c.drawLine(hx,hy,sx(sign*.26f,.13f),sy(sign*.26f,.78f,.13f),paint);
                }
                paint.setShader(null);paint.setStyle(Paint.Style.FILL);
            }
        }
        private void drawSpeech(Canvas c){
            if(owner==null||owner.prefs==null||!owner.prefs.getBoolean("bubblespeech",true)||SystemClock.uptimeMillis()>owner.speechUntil||owner.speech.isEmpty())return;
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(dp(11));p.setTypeface(Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD));
            String msg=owner.speech;
            while(p.measureText(msg)>getWidth()-dp(18)&&msg.length()>4)msg=msg.substring(0,msg.length()-2)+"…";
            float w=Math.min(getWidth()-dp(4),p.measureText(msg)+dp(14));
            p.setColor(0xff29384c);c.drawRoundRect((getWidth()-w)/2,dp(3),(getWidth()+w)/2,dp(26),dp(10),dp(10),p);
            p.setColor(0xfffff2d5);p.setTextAlign(Paint.Align.CENTER);c.drawText(msg,getWidth()/2f,dp(18),p);
        }
        // A continuous tapered silhouette instead of disconnected spheres.
        private final Path tailPath=new Path();
        private final float[] tx=new float[21],ty=new float[21],nx=new float[21],ny=new float[21],tr=new float[21];
        private void buildTail(){
            float wave=(float)Math.sin(motion.animationClock*2.35f-motion.phase*.35f)*(.06f+.07f*motion.gait);
            for(int i=0;i<21;i++){
                float t=i/20f;
                float x=(wave+inertia)*t*t+.24f*(float)Math.sin(t*2.0f)+lean*.7f*t;
                float y=.64f+1.50f*t-.12f*t*t;
                // Big curved tail turning gently back towards the head.
                float z=-.23f-.91f*(float)Math.sin(t*1.85f);
                tx[i]=partX(x,y,z);ty[i]=sy(x,y,z);
                float fluff=(float)Math.pow(Math.max(0,Math.sin(Math.PI*t)),.66);
                tr[i]=scale*(.065f+.38f*fluff)*(1-.18f*Math.abs(cos));
            }
            for(int i=0;i<21;i++){
                int a=Math.max(i-1,0),b=Math.min(i+1,20);
                float dx=tx[b]-tx[a],dy=ty[b]-ty[a],l=Math.max(.001f,(float)Math.hypot(dx,dy));
                nx[i]=-dy/l;ny[i]=dx/l;
            }
            tailPath.reset();
            tailPath.moveTo(tx[0]+nx[0]*tr[0],ty[0]+ny[0]*tr[0]);
            for(int i=1;i<21;i++){
                float x=tx[i]+nx[i]*tr[i],y=ty[i]+ny[i]*tr[i];
                float px=tx[i-1]+nx[i-1]*tr[i-1],py=ty[i-1]+ny[i-1]*tr[i-1];
                tailPath.quadTo(px,py,(px+x)*.5f,(py+y)*.5f);
            }
            tailPath.quadTo(tx[20]+nx[20]*tr[20],ty[20]+ny[20]*tr[20],tx[20]-nx[20]*tr[20],ty[20]-ny[20]*tr[20]);
            for(int i=19;i>=0;i--){
                float x=tx[i]-nx[i]*tr[i],y=ty[i]-ny[i]*tr[i];
                float px=tx[i+1]-nx[i+1]*tr[i+1],py=ty[i+1]-ny[i+1]*tr[i+1];
                tailPath.quadTo(px,py,(px+x)*.5f,(py+y)*.5f);
            }
            tailPath.close();
        }
        float cut;
        private final Path silk=new Path();
        private void ronin(Canvas c){
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);
            float face=sin<0?-1:1;
            c.save();c.translate(ox,sy(0,1.81f,0));c.scale(scale*face,scale);
            float wave=.085f*(float)Math.sin(motion.animationClock*6);
            for(int j=0;j<2;j++){
                float a=j==0?wave:-wave+.17f;
                silk.reset();silk.moveTo(-.32f,0);silk.cubicTo(-.68f,-.2f,-1.03f,a+.26f,-1.51f+j*.19f,a-.1f);
                silk.cubicTo(-1.09f,a+.46f,-.76f,-.02f,-.33f,.09f);silk.close();
                paint.setColor(j==0?0xff911b17:0xffce281a);c.drawPath(silk,paint);
            }
            paint.setColor(0xff9f1713);c.drawOval(-.49f,-.064f,.48f,.069f,paint);
            paint.setColor(0xffee4931);c.drawOval(-.44f,-.058f,.43f,-.004f,paint);
            paint.setColor(0xffffca65);c.drawCircle(.30f,.005f,.048f,paint);
            c.restore();
            if(motion.climbPose>.05f||motion.parachute>.02f||cos<-.75f)return;
            c.save();c.translate(ox,sy(0,.92f,0));c.scale(scale*face,scale);
            paint.setColor(0xff201f20);
            c.drawOval(-.39f,-.32f,.39f,.33f,paint);
            for(int i=0;i<4;i++){
                float y=-.29f+i*.145f;
                paint.setColor(0xff46433e);c.drawRect(-.32f,y,.34f,y+.09f,paint);
                paint.setColor(0xffcbae77);c.drawRect(-.32f,y,.34f,y+.016f,paint);
                c.drawCircle(-.24f,y+.05f,.023f,paint);c.drawCircle(.26f,y+.05f,.023f,paint);
            }
            paint.setColor(0xff92251b);c.drawRect(-.37f,.19f,.37f,.285f,paint);
            c.restore();
            float[] hand=grips[sin>0?0:1];
            c.save();c.translate(partX(hand[0],hand[1],hand[2]),sy(hand[0],hand[1],hand[2]));
            c.scale(face*scale,scale);
            c.rotate(cut>0?46-147*cut/.36f:17+3*(float)Math.sin(motion.phase)*motion.gait);
            paint.setColor(0xff19191b);c.drawRect(-.31f,-.052f,.21f,.052f,paint);
            paint.setColor(0xffd5a750);c.drawRect(.16f,-.15f,.22f,.15f,paint);
            for(int k=0;k<4;k++)c.drawRect(-.3f+k*.058f,-.046f,-.28f+k*.058f,.046f,paint);
            silk.reset();silk.moveTo(.22f,-.06f);silk.quadTo(.91f,-.044f,1.42f,-.18f);
            silk.quadTo(1.31f,.021f,.22f,.055f);silk.close();
            paint.setColor(0xff242224);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.045f);c.drawPath(silk,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(0xfffff6dc);c.drawPath(silk,paint);
            paint.setColor(0xff474039);c.drawCircle(0,0,.108f,paint);c.restore();
        }
        private void drawTail(Canvas c){
            paint.setShader(new LinearGradient(tx[11]-scale*.3f,ty[20],tx[8]+scale*.40f,ty[0],
                owner==null?new int[]{0xff91877a,0xff4a4540,0xff282527,0xff16161a}:new int[]{0xffffc887,0xffe99447,0xffc8672c,0xffbe5b25},null,Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);c.drawPath(tailPath,paint);paint.setShader(null);
            softTone(c,tailPath,tx[12]-scale*.10f,ty[12]-scale*.12f,scale*.56f,0x55ffe1a7);
        }
        private float mix(float a,float b,float t){return a+(b-a)*t;}
        @Override protected void onDraw(Canvas c){
            scale=getWidth()/3.6f;ox=getWidth()/2f;
            // Under every normal pose the lower edge is the real ground plane.
            // Flying and climbing retain room for the props above/below.
            oy=getHeight()*(.86f+.115f*motion.y);
            boolean dancing=motion.activity==MotionController.Activity.DANCE;
            boolean napping=motion.activity==MotionController.Activity.NAP;
            float dance=dancing?(float)Math.sin(motion.miniProgress*Math.PI*8)*motion.mini:0;
            sway=dance*scale*.10f;
            sin=(float)Math.sin(motion.heading);cos=(float)Math.cos(motion.heading);
            // Put the silhouette closer to the edge of its transparent square.
            // Props retain their full margins; soften transitions into activities.
            float free=!motion.manual&&motion.activity==MotionController.Activity.NONE&&motion.lift<.001f?1:0;
            float sideWeight=Math.max(0,1-(1-motion.x)*6)-Math.max(0,1-motion.x*6);
            float towardWall=sideWeight*sin>0?.19f:0;
            float targetX=sideWeight*Math.max(Math.max(.19f*Math.abs(cos),towardWall)*free,.26f*motion.climbPose);
            float targetY=-Math.max(0,1-motion.y*6)*.15f*motion.climbPose;
            edgeShiftX+=(targetX-edgeShiftX)*.12f;edgeShiftY+=(targetY-edgeShiftY)*.12f;
            ox+=edgeShiftX*getWidth();oy+=edgeShiftY*getHeight();
            parts.clear();
            float jumpPose=Math.max(externalAirPose,Math.min(1,motion.lift/.70f));
            float ride=motion.riding,seat=motion.seated;
            float climb=motion.climbPose;
            float para=motion.activity==MotionController.Activity.PARACHUTE&&
                (motion.scene==MotionController.Scene.PARACHUTE_DROP||motion.scene==MotionController.Scene.PARACHUTE_LAND)?
                Math.max(motion.parachute,motion.scene==MotionController.Scene.PARACHUTE_DROP?.5f:0):0;
            boolean bike=motion.activity==MotionController.Activity.BIKE;
            boolean scooter=motion.activity==MotionController.Activity.SCOOTER;
            boolean skate=motion.activity==MotionController.Activity.SKATE;
            boolean rocket=motion.activity==MotionController.Activity.ROCKET;
            boolean balloon=motion.activity==MotionController.Activity.BALLOON;
            float walk=motion.gait*(1-ride)*(1-seat)*(1-jumpPose);
            float airSwing=(float)Math.sin(motion.animationClock*2.7f)*para;
            sway+=airSwing*scale*.075f;
            breath=(float)Math.sin(motion.animationClock*3.4f)*.009f*(1-ride);
            bob=(.012f*(float)Math.cos(motion.phase*2)*walk-.065f*motion.landing)*(1-ride);
            lean=motion.turnLean*(1-.82f*ride)+dance*.06f+airSwing*.095f;
            float grip=easeRim(0,.10f)*(1-easeRim(.56f,.92f));
            float crouch=easeRim(.22f,.58f)*(1-easeRim(.66f,1));
            float air=externalAirPose*(1-para);
            float pitch=(bike||scooter?.10f*ride:0)+.04f*walk+.26f*crouch+.1f*motion.landing;
            for(int side:new int[]{-1,1}){
                float a=motion.phase+(side==1?0:(float)Math.PI);
                float stride=MotionController.stepForward(a)*walk/MotionController.STEP_SPAN;
                float swing=MotionController.stepLift(a)*walk;
                float hx=side*.205f,hy=.63f,hz=-.02f;
                float fx=side*.24f,fy=.105f+swing,fz=.04f+MotionController.stepForward(a)*walk;
                // Two-link knee solution in the sagittal plane, always
                // bending forward rather than inverted behind the hip.
                float dy=fy-hy,dz=fz-hz;
                float distance=Math.max(.001f,(float)Math.hypot(dy,dz));
                float bend=(float)Math.sqrt(Math.max(0,.325f*.325f-distance*distance*.25f));
                float kx=side*.24f,ky=(hy+fy)*.5f+dz/distance*bend,kz=(hz+fz)*.5f-dy/distance*bend;
                float tuck=Math.min(1,jumpPose*.83f);
                fy=mix(fy,.30f,tuck);fz=mix(fz,.20f,tuck);
                ky=mix(ky,.47f,tuck);kz=mix(kz,.43f,tuck);
                ky+=motion.landing*.04f;kz+=motion.landing*.17f;hy-=motion.landing*.05f;
                fy=mix(fy,.48f,seat);fz=mix(fz,.64f,seat);
                ky=mix(ky,.59f,seat);kz=mix(kz,.35f,seat);
                if(bike){
                    float pa=motion.ridePhase*1.35f+(side==1?0:(float)Math.PI);
                    float py=.40f+(float)Math.sin(pa)*.18f,pz=.04f+(float)Math.cos(pa)*.18f;
                    hx=mix(hx,side*.21f,ride);hz=mix(hz,-.19f,ride);hy=mix(hy,.79f,ride);
                    fx=mix(fx,side*.23f,ride);fy=mix(fy,py-.25f+.085f,ride);fz=mix(fz,pz-.04f,ride);
                    ky=mix(ky,(.79f+py-.25f)*.5f+.09f,ride);
                    kz=mix(kz,.22f+pz*.44f,ride);
                }else if(scooter||skate){
                    float push=scooter&&side==-1?Math.max(0,(float)Math.sin(motion.ridePhase*.85f)):0;
                    fx=mix(fx,side*.15f,ride);fy=mix(fy,.165f-push*.12f,ride);
                    fz=mix(fz,side*.25f-push*.65f,ride);
                    ky=mix(ky,.40f,ride);kz=mix(kz,.16f+side*.12f-push*.20f,ride);
                }else if(rocket||balloon){
                    fy=mix(fy,.31f,ride);fz=mix(fz,.23f,ride);
                    ky=mix(ky,.54f,ride);kz=mix(kz,.34f,ride);
                    if(rocket){
                        hx=mix(hx,side*.13f,ride);kx=mix(kx,side*.13f,ride);fx=mix(fx,side*.12f,ride);
                        hy=mix(hy,.59f,ride);hz=mix(hz,-.10f,ride);
                        fy=mix(fy,.48f,ride);fz=mix(fz,.20f,ride);ky=mix(ky,.56f,ride);kz=mix(kz,.13f,ride);
                    }
                }
                float reach=(float)Math.sin(a);
                fy=mix(fy,.22f+.24f*Math.max(0,reach),climb);
                fz=mix(fz,.43f,climb);ky=mix(ky,.48f+.12f*Math.max(0,reach),climb);kz=mix(kz,.36f,climb);
                float knee=easeRim(side>0?.19f:.48f,side>0?.48f:.76f)*(1-easeRim(.75f,1));
                kx+=side*.13f*knee;
                ky=mix(ky,Math.min(.83f,handLevel-.05f),knee);
                kz=mix(kz,.64f,knee);
                fy=mix(fy,Math.max(.11f,handLevel-.14f),knee);
                fz=mix(fz,side>0?.18f:-.13f,knee);
                hy+=.17f*crouch;
                fy=mix(fy,.36f-.23f*fall+.08f*side,air);
                fz=mix(fz,.09f+side*(.29f-.13f*fall),air);
                ky=mix(ky,.56f-.22f*fall+.08f*side,air);
                float flutter=(float)Math.sin(motion.animationClock*4.2f+side*1.25f);
                fy=mix(fy,.19f+.045f*side+.045f*flutter,para);fz=mix(fz,.24f+.075f*flutter,para);
                ky=mix(ky,.46f+.035f*flutter,para);kz=mix(kz,.35f+.055f*flutter,para);
                if(dancing){
                    float beat=(float)Math.sin(motion.miniProgress*Math.PI*12+side*Math.PI*.5f);
                    fy+=Math.max(0,beat)*.12f*motion.mini;fz+=beat*.09f*motion.mini;
                }
                feet[side<0?0:1][0]=fx;feet[side<0?0:1][1]=fy;feet[side<0?0:1][2]=fz+.055f;
                if(!rocket||ride<.94f){
                    limbChain(hx,hy,hz,kx,ky,kz,fx,fy,fz,.146f,.117f);
                    ball(fx,fy,fz+.055f,.151f,.087f,FUR);
                    detail(fx,fy+.045f,fz+.16f,.058f,.019f,0xffed9f5b);
                }
                float gesture=(dancing?(.28f+side*dance*.32f)*motion.mini:0)+jumpPose*.28f;
                if(side==1&&(motion.activity==MotionController.Activity.BUBBLES||motion.activity==MotionController.Activity.TELESCOPE||motion.activity==MotionController.Activity.PRESENT||motion.activity==MotionController.Activity.ACORN||motion.activity==MotionController.Activity.FISH||motion.activity==MotionController.Activity.UMBRELLA||motion.activity==MotionController.Activity.PAINT||motion.activity==MotionController.Activity.KITE))
                    gesture+=.42f*motion.mini;
                if(motion.activity==MotionController.Activity.WAVE&&side==1)gesture+=(.51f+.20f*(float)Math.sin(motion.miniProgress*35))*motion.mini;
                if(motion.activity==MotionController.Activity.DRUM)gesture+=(.2f+.17f*(float)Math.sin(motion.miniProgress*31+side))*motion.mini;
                float ax=side*.34f,ay=1.19f,az=pitch;
                float handX=side*(.43f+gesture*.45f),handY=.79f+gesture,handZ=-stride*.27f+.08f;
                float elbowX=side*.47f,elbowY=.97f+gesture*.33f,elbowZ=-stride*.18f-.04f;
                handY=mix(handY,.97f,seat);handZ=mix(handZ,.39f,seat);
                if(bike||scooter){
                    handX=mix(handX,side*(bike?.29f:.27f),ride);
                    handY=mix(handY,bike?.93f:1.01f,ride);handZ=mix(handZ,bike?.615f:.585f,ride);
                    elbowX=mix(elbowX,side*.39f,ride);elbowY=mix(elbowY,1.04f,ride);elbowZ=mix(elbowZ,.26f,ride);
                }else if(skate){
                    handX=mix(handX,side*.73f,ride);handY=mix(handY,1.09f,ride);
                    elbowX=mix(elbowX,side*.54f,ride);elbowY=mix(elbowY,1.15f,ride);
                }else if(rocket||balloon){
                    handX=mix(handX,side*(rocket?.20f:.36f),ride);
                    handY=mix(handY,rocket?.93f:.74f,ride);handZ=mix(handZ,rocket?.36f:.37f,ride);
                    elbowX=mix(elbowX,side*.37f,ride);elbowZ=mix(elbowZ,.12f,ride);
                }
                handX=mix(handX,side*.28f,climb);handY=mix(handY,1.48f-.36f*reach,climb);
                handZ=mix(handZ,.60f,climb);elbowY=mix(elbowY,1.25f-.17f*reach,climb);elbowZ=mix(elbowZ,.32f,climb);
                handX=mix(handX,side*.4f,grip);
                handY=mix(handY,handLevel-.14f,grip);
                handZ=mix(handZ,.68f,grip);
                elbowY=mix(elbowY,.62f+.37f*handLevel,grip);
                elbowX=mix(elbowX,side*.59f,grip);
                handX=mix(handX,side*(.42f+.38f*fall),air);
                handY=mix(handY,1.52f-.45f*fall+.19f*side*(1-fall),air);
                elbowY=mix(elbowY,1.29f-.23f*fall,air);
                handZ+=.27f*motion.landing;handY-=.21f*motion.landing;
                handX=mix(handX,side*.88f,balance);
                handY=mix(handY,1.18f+side*.14f*(float)Math.sin(motion.animationClock*8),balance);
                elbowX=mix(elbowX,side*.61f,balance);
                float tug=(float)Math.sin(motion.animationClock*3.1f+side*1.1f);
                handX=mix(handX,side*(.49f+.031f*tug),para);
                handY=mix(handY,1.47f+.12f*tug,para);handZ=mix(handZ,.10f+.055f*tug+.31f*Math.abs(sin),para);
                elbowX=mix(elbowX,side*(.53f+.04f*tug),para);elbowY=mix(elbowY,1.19f+.07f*tug,para);
                if(dancing){
                    float beat=(float)Math.sin(motion.miniProgress*Math.PI*12+side*Math.PI*.5f);
                    handX=mix(handX,side*(.53f+.14f*beat),motion.mini);
                    handY=mix(handY,1.22f+.36f*beat,motion.mini);
                    handZ=mix(handZ,.19f+.12f*beat,motion.mini);
                    elbowY=mix(elbowY,1.15f+.15f*beat,motion.mini);
                    elbowX=mix(elbowX,side*.52f,motion.mini);
                }
                if(owner==null&&side==(sin>0?-1:1)&&climb<.05f&&para<.05f){
                    handZ=.48f;handY=.95f+.15f*cut/.36f;elbowZ=.22f;
                }
                grips[side<0?0:1][0]=handX;grips[side<0?0:1][1]=handY;grips[side<0?0:1][2]=handZ;
                limbChain(ax,ay,az,elbowX,elbowY,elbowZ,handX,handY,handZ,.123f,.096f);
                ball(handX,handY,handZ,.115f,.108f,FUR);
                detail(handX,handY+.035f,handZ+.075f,.048f,.028f,0xfff2b575);
            }
            ball(0,.71f,-.015f,.34f,.24f,FUR);
            shapedBall(0,.99f,pitch*.45f,.385f,.47f,FUR,BELLY);
            if(cos>-.32f)shapedBall(0,.94f,.275f+pitch*.45f,.255f,.36f,CREAM,BELLY);
            ball(0,1.27f,.10f+pitch,.34f,.09f,owner==null?0xffb22619:SCARF);
            ball(.13f,1.21f,.31f+pitch,.085f,.13f,owner==null?0xff891c13:SCARF);
            detail(.13f,1.23f,.40f+pitch,.035f,.043f,0xffa4efe0);
            float headY=1.60f+.018f*(float)Math.sin(motion.phase)*walk;
            float headZ=pitch+.018f*(float)Math.sin(motion.animationClock*1.7f);
            shapedBall(0,headY,headZ,.49f,.43f,FUR,HEAD);
            // Longer, soft squirrel ears with an inner warm pink insert.
            float blinkClock=motion.animationClock%4.7f;
            float open=napping&&motion.seated>.5f?.05f:blinkClock>4.49f?Math.max(.06f,Math.abs(blinkClock-4.595f)/.105f):1;
            for(int side:new int[]{-1,1}){
                float earMove=(float)Math.sin(motion.phase-side*.7f)*walk*.035f;
                shapedBall(side*.34f,headY+.37f+earMove,headZ-.015f,.163f,.225f,FUR,EAR);
                float visible=-side*sin*.48f+cos*.88f;
                if(visible>-.24f){
                    shapedBall(side*.34f,headY+.38f+earMove,headZ+.115f,.105f,.151f,INNER_EAR,INNER);
                }
                if(visible>-.08f){
                    float width=.38f+.62f*Math.min(1,Math.max(0,visible));
                    ball(side*.172f,headY+.035f,headZ+.385f,.143f*width,.168f,CREAM);
                    detail(side*.172f,headY+.035f,headZ+.421f,.097f*width,.124f*open,0xff794228);
                    detail(side*.172f,headY+.035f,headZ+.438f,.072f*width,.097f*open,EYE);
                    if(open>.45f){
                        detail(side*.172f-.023f,headY+.078f,headZ+.464f,.028f*width,.035f,0xfffffbef);
                        detail(side*.172f+.024f,headY-.012f,headZ+.46f,.012f*width,.015f,0xffffd6a5);
                    }
                    detail(side*.172f,headY+.21f,headZ+.41f,.091f*width,.018f,0xffa65b30);
                }
            }
            // One cream muzzle instead of two outlined cheek "balls".
            if(cos>-.35f){
                ball(0,headY-.135f,headZ+.402f,.224f,.132f,CREAM);
                detail(0,headY-.105f,headZ+.525f,.084f,.052f,EYE);
                detail(-.022f,headY-.089f,headZ+.55f,.023f,.013f,0xfff4d0b1);
                detail(0,headY-.201f,headZ+.49f,.044f,.017f,0xff9a533a);
                // Tiny whisker dots, not separate cheek joints.
                for(int sgn:new int[]{-1,1}){
                    detail(sgn*.13f,headY-.144f,headZ+.47f,.013f,.013f,0xffb67d50);
                    detail(sgn*.17f,headY-.17f,headZ+.458f,.011f,.011f,0xffb67d50);
                }
            }
            // Calibrate the actual lower paw, not the transparent overlay
            // rectangle, against the floor. Keep the saved plane while jumping.
            if(motion.onFloor()&&ride<.01f&&seat<.01f&&climb<.01f&&para<.01f){
                if(motion.grounded()){
                    float lowest=-10000f;
                    for(float[] foot:feet){
                        float footScale=scale*(1+depth(foot[0],foot[2])*.08f);
                        lowest=Math.max(lowest,sy(foot[0],foot[1],foot[2])+.087f*footScale);
                    }
                    floorVisualOffset=Math.max(-scale*.23f,Math.min(scale*.24f,getHeight()-dp(1)-lowest));
                }
                oy+=floorVisualOffset;
            }else floorVisualOffset=0;
            buildTail();anchorSideWalls();prepareCoat();
            // A compact contact shadow, not a blurred halo.
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(0x350c0805);
            if(owner!=null&&motion.onFloor()&&climb<.01f&&motion.flame<.001f){
                float shadowScale=1-jumpPose*.32f,shadowY=Math.min(oy-scale*.045f,getHeight()-scale*.04f);
                paint.setColor(0x230b111d);c.drawOval(ox-scale*.77f*shadowScale,shadowY-scale*.07f,ox+scale*.77f*shadowScale,shadowY+scale*.08f,paint);
                paint.setColor(0x4a0b111d);c.drawOval(ox-scale*.55f*shadowScale,shadowY-scale*.035f,ox+scale*.55f*shadowScale,shadowY+scale*.045f,paint);
            }
            chairBack(c);
            boolean depthRide=(rocket&&motion.rocket>.001f)||((bike||scooter||skate)&&motion.mini>.001f);
            if(depthRide){drawSkin(c);renderRider(c,rocket);}
            else{
                miniProps(c,false);drawParachute(c,false);drawSkin(c);
                if(cos>=-.12f)drawTail(c);
                parts.sort(Comparator.comparingDouble(this::depth));
                for(Part part:parts)drawPart(c,part);
                if(cos<-.12f)drawTail(c);
                miniProps(c,true);drawParachute(c,true);
            }
            if(owner==null)ronin(c);
            chairFront(c);
            drawSpeech(c);
            paint.setShader(null);
        }
    }
}

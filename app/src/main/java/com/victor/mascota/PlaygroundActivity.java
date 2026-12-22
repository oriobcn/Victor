package com.victor.mascota;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.content.Context;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import java.util.Random;

/** A small, local 2.5-D park. The same opaque mascot drawing is reused. */
public class PlaygroundActivity extends Activity {
    private final Forest park=new Forest();private PlaygroundPhysics world;
    private final MotionController pose=new MotionController(new Random(117));
    private Stage stage;private Stick stick;private Button action;private TextView hint;
    Button swipe,thrower,sound;
    float cameraX=5,cameraZ=4.4f,rise,saveTimer;
    boolean paused;
    void pauseMenu(){
        if(paused)return;
        paused=true;stick.reset();save();if(track!=null)track.pause();
        Forest a=park;
        String objective=a.won?"Has vencido al guardián":a.crest?"Salta las ondas del guardián y ataca entre golpes":a.opened?"Cruza el puente y trepa al roble. Entra en la casa de las copas.":a.keys==3?"Abre el cofre del sureste":"Busca las llaves del muro, la seta roja y el bosque";
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
          .setTitle("El valle de las tres llaves")
          .setMessage(objective+"\n\n"+a.keys+"/3 llaves     "+a.coins+"/20 bellotas\n"+a.money()+" para gastar  ·  "+a.ammo+" disparos\n\nDesliza a la izquierda de la pantalla para moverte. Mantén el salto para llegar más alto.\n\nA · Saltar o interactuar\nX · Giro de cola    B · Disparar")
          .setPositiveButton("Seguir",null).setNegativeButton("Guardar y salir",(d,i)->finish()).create();
        dialog.setOnDismissListener(d->{paused=false;lastFrame=android.os.SystemClock.uptimeMillis();if(running&&!isFinishing())music();});
        dialog.show();
    }
    @Override public void onBackPressed(){pauseMenu();}
    boolean muted,pad;
    android.media.AudioTrack track;
    android.media.ToneGenerator tones;
    void audio(){
        try{
            tones=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,22);
            int rate=16000;short[] tune=new short[rate*8];
            int[] notes={64,67,71,74,72,67,64,62,60,64,67,71,69,67,62,55};
            for(int i=0;i<tune.length;i++){
                double t=i/(double)rate,b=t%.5,f=440*Math.pow(2,(notes[(int)(t*2)]-69)/12.);
                tune[i]=(short)(Math.min(1,b*70)*Math.exp(-6*b)*(1800*Math.sin(6.283185*f*b)+550*Math.sin(3.14159265*f*b)));
            }
            track=new android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC,rate,android.media.AudioFormat.CHANNEL_OUT_MONO,android.media.AudioFormat.ENCODING_PCM_16BIT,tune.length*2,android.media.AudioTrack.MODE_STATIC);
            track.write(tune,0,tune.length);track.setLoopPoints(0,tune.length,-1);
        }catch(RuntimeException ignored){if(track!=null)track.release();track=null;}
    }
    void music(){if(track!=null){if(muted||paused)track.pause();else track.play();}sound.setText(muted?"♪ Off":"♪ On");}
    @Override protected void onDestroy(){if(track!=null)track.release();if(tones!=null)tones.release();super.onDestroy();}
    void save(){
        Forest a=park;
        getSharedPreferences("forest22",0).edit().putBoolean("mute",muted)
          .putInt("nuts",a.collected).putInt("keys",a.mask).putInt("kills",a.kills).putInt("foes",a.enemyMask)
          .putInt("pack",a.pack).putInt("spent",a.spent).putInt("hp",a.hp).putInt("ammo",a.ammo).putInt("boss",a.boss)
          .putBoolean("rescued",a.rescued).putBoolean("found",a.found).putBoolean("mission",a.mission).putBoolean("crest",a.crest).putBoolean("open",a.opened)
          .putFloat("shield",a.shield).putInt("armor",a.armor).putFloat("x",a.x).putFloat("z",a.z).putInt("branch",a.branch).apply();
    }
    void restore(){
        android.content.SharedPreferences p=getSharedPreferences("forest22",0);Forest a=park;
        muted=p.getBoolean("mute",false);a.collected=p.getInt("nuts",0);a.coins=Integer.bitCount(a.collected);
        a.mask=p.getInt("keys",0);a.keys=Integer.bitCount(a.mask);a.kills=p.getInt("kills",0);a.enemyMask=p.getInt("foes",0);
        a.pack=p.getInt("pack",0);a.spent=p.getInt("spent",0);a.hp=p.getInt("hp",3);a.over=a.hp==0;
        a.ammo=p.getInt("ammo",8);a.boss=p.getInt("boss",5);a.won=a.boss==0;
        a.rescued=p.getBoolean("rescued",false);a.found=p.getBoolean("found",false);a.mission=p.getBoolean("mission",false);a.crest=p.getBoolean("crest",false);a.opened=p.getBoolean("open",false);
        a.x=p.getFloat("x",5);a.z=p.getFloat("z",4.4f);a.branch=p.getInt("branch",-1);
        if(a.branch>=0){a.x=a.plank(a.branch);a.h=a.altitude(a.branch);}
        cameraX=a.x;cameraZ=a.z;rise=Math.max(0,a.h-1.6f);a.safe=1;a.shield=p.getFloat("shield",0);a.armor=p.getInt("armor",2);a.locked=true;
    }
    void controls(boolean gamepad){
        pad=gamepad;int vis=pad?View.GONE:View.VISIBLE;
        stick.setVisibility(vis);action.setVisibility(vis);swipe.setVisibility(vis);thrower.setVisibility(vis);
    }
    void detect(){
        for(int id:InputDevice.getDeviceIds()){
            InputDevice device=InputDevice.getDevice(id);
            if(device!=null&&device.supportsSource(InputDevice.SOURCE_GAMEPAD)){controls(true);return;}
        }
        if(pad){controls(false);park.input(0,0);}
    }
    void strike(){if(park.inside&&!park.cave)park.buy(1);else park.attack();}
    void shoot(){if(park.inside&&!park.cave)park.buy(2);else park.fire();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_BUTTON_START){if(e.getAction()==KeyEvent.ACTION_DOWN)pauseMenu();return true;}
        if(k!=KeyEvent.KEYCODE_BUTTON_A&&k!=KeyEvent.KEYCODE_BUTTON_X&&k!=KeyEvent.KEYCODE_BUTTON_B)return super.dispatchKeyEvent(e);
        if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
            if(k==KeyEvent.KEYCODE_BUTTON_A)park.press();else if(k==KeyEvent.KEYCODE_BUTTON_X)strike();else shoot();
        }else if(k==KeyEvent.KEYCODE_BUTTON_A&&e.getAction()==KeyEvent.ACTION_UP)park.release();
        return true;
    }
    @Override public boolean onGenericMotionEvent(MotionEvent e){
        if(!e.isFromSource(InputDevice.SOURCE_JOYSTICK))return super.onGenericMotionEvent(e);
        float x=e.getAxisValue(MotionEvent.AXIS_X)+e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float z=e.getAxisValue(MotionEvent.AXIS_Y)+e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if(Math.hypot(x,z)<.16)park.input(0,0);else park.input(x,z);return true;
    }
    Button add(FrameLayout root,String text,int right,int bottom,int width){
        Button b=button(text);b.setTextSize(12);b.setPadding(0,0,0,0);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(width),dp(48),Gravity.BOTTOM|Gravity.RIGHT);
        lp.setMargins(0,0,dp(right),dp(bottom));root.addView(b,lp);return b;
    }
    void update(float dt){
        Forest a=park;
        float gain=1-(float)Math.exp(-dt*8);
        if(Math.abs(a.x-cameraX)>6||Math.abs(a.z-cameraZ)>5)gain=1;
        cameraX+=(a.x+a.vx*.12f-cameraX)*gain;cameraZ+=(a.z-cameraZ)*gain;
        rise+=(Math.max(0,a.h-1.65f)-rise)*gain;
        if(a.event!=0){
            if(tones!=null&&!muted)tones.startTone(a.event==2?android.media.ToneGenerator.TONE_PROP_ACK:a.event==4?android.media.ToneGenerator.TONE_PROP_NACK:android.media.ToneGenerator.TONE_PROP_BEEP,85);
            a.event=0;
        }
        boolean shop=a.inside&&!a.cave;
        String t=shop?((a.pack&1)!=0?"Doble ✓":"Doble · 4"):"Giro",b=shop?((a.pack&2)!=0?"Pañuelo ✓":"Pañuelo · 2"):"Tiro · "+a.ammo;
        boolean active=!a.over&&!a.won&&!a.cave;
        swipe.setEnabled(active&&(!shop||(a.pack&1)==0));thrower.setEnabled(active&&(shop?(a.pack&2)==0:a.ammo>0));
        if(!t.contentEquals(swipe.getText()))swipe.setText(t);
        if(!b.contentEquals(thrower.getText()))thrower.setText(b);
        saveTimer+=dt;if(saveTimer>2){saveTimer=0;save();detect();}
    }
    private boolean running;
    private long lastFrame;
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private final Runnable frame=new Runnable(){
        public void run(){
            if(!running||stage==null)return;
            if(paused){stage.postOnAnimation(this);return;}
            long now=android.os.SystemClock.uptimeMillis();
            float dt=Math.min(.05f,(now-lastFrame)/1000f);lastFrame=now;
            int steps=Math.max(1,(int)Math.ceil(dt/.017f));for(int i=0;i<steps;i++)world.tick(dt/steps);update(dt);
            String label,text;
            switch(world.state){
                case CLIMB:label="Lanzarse";text=world.h>=PlaygroundPhysics.WALL_HEIGHT?"En la cima · Baja o lánzate":"Mueve el joystick o suelta para parar";break;
                case FREEFALL:label="Abrir";text="Pulsa Abrir para desplegar el paracaídas";break;
                case CHUTE:label="Planeando";text="Dirige el vuelo con el joystick";break;
                case JUMP:label="Saltando";text="Dirige el salto con el joystick";break;
                default:label=world.nearWall()?"Trepar":"Saltar";text=world.nearWall()?"Pulsa Trepar para agarrarte":"Acércate a la pared para trepar";
            }
            text=park.guide();
            if(park.pulling)label="Subiendo";
            if(!park.tree&&park.edge()>=1)label="Lanzarse";

            label=park.label(label);
            if(!label.contentEquals(action.getText()))action.setText(label);
            action.setEnabled(!park.pulling);
            if(!text.contentEquals(hint.getText()))hint.setText(text);
            stage.invalidate();stage.postOnAnimation(this);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        world=park;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        FrameLayout root=new FrameLayout(this);
        stage=new Stage(this);root.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        Button back=button("Ⅱ  Pausa");back.setPadding(0,0,0,0);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(93),dp(44),Gravity.TOP|Gravity.LEFT);bp.setMargins(dp(15),dp(20),0,0);
        root.addView(back,bp);back.setOnClickListener(v->pauseMenu());
        hint=new TextView(this);hint.setTextSize(13);hint.setTextColor(0xff284f4b);hint.setGravity(Gravity.CENTER);
        GradientDrawable hbg=new GradientDrawable();hbg.setColor(0xfffff9e8);hbg.setCornerRadius(dp(18));hint.setBackground(hbg);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(dp(264),dp(46),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        hp.topMargin=getResources().getDisplayMetrics().widthPixels>getResources().getDisplayMetrics().heightPixels?dp(12):dp(70);root.addView(hint,hp);
        stick=new Stick(this);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(Math.min(dp(245),getResources().getDisplayMetrics().widthPixels/2),dp(205),Gravity.BOTTOM|Gravity.LEFT);
        sp.setMargins(0,0,0,0);root.addView(stick,sp);
        action=button("Saltar");action.setPadding(0,0,0,0);action.setTextColor(0xff402b21);action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffffc456));FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(dp(100),dp(60),Gravity.BOTTOM|Gravity.RIGHT);
        ap.setMargins(0,0,dp(15),dp(37));root.addView(action,ap);PressAction.bind(action,park::press);
        action.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)v.performClick();
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)park.release();
            return true;
        });
        swipe=add(root,"Giro",122,38,74);thrower=add(root,"Tiro",24,103,94);
        PressAction.bind(swipe,this::strike);PressAction.bind(thrower,this::shoot);
        sound=button("♪ On");sound.setPadding(0,0,0,0);
        FrameLayout.LayoutParams audioParams=new FrameLayout.LayoutParams(dp(72),dp(44),Gravity.TOP|Gravity.RIGHT);
        audioParams.setMargins(0,dp(20),dp(12),0);root.addView(sound,audioParams);
        sound.setOnClickListener(v->{muted=!muted;music();});
        restore();audio();detect();setContentView(root);
    }
    private Button button(String text){
        Button b=new Button(this);b.setText(text);b.setTextSize(14);b.setTextColor(Color.WHITE);b.setAllCaps(false);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff2b615b);bg.setStroke(dp(1),0xffdaeaba);bg.setCornerRadius(dp(24));b.setBackground(bg);
        return b;
    }
    @Override protected void onResume(){super.onResume();music();detect();running=true;lastFrame=android.os.SystemClock.uptimeMillis();stage.postOnAnimation(frame);}
    @Override protected void onPause(){save();if(track!=null)track.pause();running=false;if(stage!=null)stage.removeCallbacks(frame);world.input(0,0);if(stick!=null)stick.reset();super.onPause();}
    private final class Stick extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float x,z;int pointer=-1;float originX,originZ;
        Stick(Context c){super(c);setContentDescription("Joystick de cuatro direcciones");setClickable(true);}
        void reset(){x=z=0;pointer=-1;world.input(0,0);invalidate();}
        void set(float px,float py){
            float r=dp(43);x=(px-originX)/r;z=(py-originZ)/r;
            float n=(float)Math.hypot(x,z);if(n>1){x/=n;z/=n;}if(n<.12f){x=z=0;}
            world.input(x,z);invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:pointer=e.getPointerId(0);originX=e.getX();originZ=e.getY();set(e.getX(),e.getY());return true;
                case MotionEvent.ACTION_MOVE:int i=e.findPointerIndex(pointer);if(i>=0)set(e.getX(i),e.getY(i));return true;
                case MotionEvent.ACTION_POINTER_UP:if(e.getPointerId(e.getActionIndex())==pointer)reset();return true;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:reset();performClick();return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){super.performClick();return true;}
        @Override protected void onDraw(Canvas c){
            if(pointer<0)return;
            p.setColor(0xff255554);c.drawCircle(originX,originZ,dp(23),p);
            p.setColor(0xffffdf88);c.drawCircle(originX+x*dp(19),originZ+z*dp(19),dp(10),p);
        }
    }
    private final class Stage extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);final Path path=new Path();
        final PetService.PetView squirrel;
        int petSize;
        Stage(Context c){super(c);squirrel=new PetService.PetView(c,pose,null);pose.manual=true;pose.x=.5f;pose.y=1;}
        static final float DEPTH_SCALE=.34f;
        float unit(){return Math.min(getWidth()/6.65f,getHeight()/6.8f);}
        float worldX(float x){return getWidth()*.5f+(x-Math.max(3,Math.min(45,cameraX)))*unit();}
        float worldY(float z){return getHeight()*.665f+(z-cameraZ)*unit()*DEPTH_SCALE+rise*verticalScale();}
        float verticalScale(){return unit()*.92f;}
        void fill(Canvas c,int color,float l,float t,float r,float b){p.setShader(null);p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawRect(l,t,r,b,p);}
        void hill(Canvas c,int col,float y,float a,float b){
            float w=getWidth();p.setColor(col);path.reset();path.moveTo(0,y);
            path.cubicTo(w*.18f,y-a,w*.30f,y+b,w*.50f,y-a*.46f);
            path.cubicTo(w*.72f,y-a,w*.88f,y+b,w,y-a*.24f);
            path.lineTo(w,getHeight());path.lineTo(0,getHeight());path.close();c.drawPath(path,p);
        }
        void cloud(Canvas c,float x,float y,float r){
            p.setColor(0xfffff8e6);c.drawOval(x-r,y-r*.22f,x+r,y+r*.38f,p);
            c.drawCircle(x-r*.35f,y,r*.44f,p);c.drawCircle(x+r*.16f,y-r*.17f,r*.58f,p);c.drawCircle(x+r*.63f,y+r*.06f,r*.37f,p);
        }
        void wall(Canvas c){
            float l=worldX(PlaygroundPhysics.WALL_LEFT),r=worldX(PlaygroundPhysics.WALL_RIGHT),
                bottom=worldY(PlaygroundPhysics.WALL_FRONT),top=bottom-verticalScale()*PlaygroundPhysics.WALL_HEIGHT;
            float lip=dp(8),rad=dp(6);
            p.setColor(0xffa0b877);c.drawOval(l-dp(10),bottom-dp(3),r+dp(14),bottom+dp(15),p);
            p.setShader(new LinearGradient(l,top,r,bottom,0xffdba975,0xffb77c50,Shader.TileMode.CLAMP));
            c.drawRoundRect(l,top,r,bottom,rad,rad,p);p.setShader(null);
            p.setColor(0xff825e45);p.setStrokeWidth(dp(.9f));
            int rows=7,cols=6;
            for(int row=1;row<rows;row++){
                float y=top+(bottom-top)*row/rows;c.drawLine(l,y,r,y,p);
                float y2=top+(bottom-top)*(row+1)/rows;
                for(int j=0;j<cols;j++){float x=l+(r-l)*(j+.5f*(row%2))/cols;if(x>l+dp(3)&&x<r-dp(3))c.drawLine(x,y,x,y2,p);}
            }
            p.setColor(0xfff0cc95);c.drawRoundRect(l-dp(3),top-lip,r+dp(3),top+dp(6),dp(5),dp(5),p);
            // Holds in varied muted, tactile colours.
            int[] colors={0xff4a8781,0xffe2b35e,0xff9f624a,0xffa88eae};
            for(int row=0;row<6;row++)for(int col=0;col<4;col++){
                float x=l+(r-l)*(.13f+.24f*col+(row%2==0?.015f:-.015f));
                float y=bottom-(row+.65f)*(bottom-top)/6.7f,radius=dp(3.2f);
                p.setColor(0xff90583d);c.drawOval(x-radius,y-radius*.5f,x+radius,y+radius,p);
                p.setColor(colors[(row+col)%colors.length]);c.drawOval(x-radius,y-radius*.8f,x+radius,y+radius*.55f,p);
            }
        }
        void oval(Canvas c,int color,float x,float y,float a,float b){
            p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawOval(x-a,y-b,x+a,y+b,p);
        }
        void cabin(Canvas c,float x,float y){
            fill(c,0xff65372a,x-.86f,y-1.42f,x+.86f,y);
            for(int j=0;j<7;j++)fill(c,j%2==0?0xffce7944:0xffe39956,x-.81f,y-1.34f+j*.19f,x+.81f,y-1.16f+j*.19f);
            oval(c,0xff15564c,x,y-1.36f,1.14f,.54f);
            oval(c,0xff308563,x-.04f,y-1.54f,1.02f,.47f);
            oval(c,0xff66b458,x-.24f,y-1.73f,.65f,.31f);
            fill(c,0xff552f2c,x-.31f,y-.86f,x+.31f,y);
            oval(c,0xff552f2c,x,y-.85f,.31f,.29f);
            oval(c,0xffffda68,x+.19f,y-.44f,.05f,.05f);
            for(int j=-1;j<=1;j+=2)oval(c,0xfffeea94,x+j*.56f,y-.68f,.15f,.22f);
        }
        void woods(Canvas c){
            Forest a=park;float t=a.clock;
            c.save();c.translate(worldX(0),worldY(0));c.scale(unit(),unit());
            cabin(c,3,7*DEPTH_SCALE);
            oval(c,0xff805239,3.8f,2.1f,.33f,.42f);
            for(int j=-1;j<=1;j+=2){
                oval(c,0xffffd990,3.8f+j*.14f,2,.15f,.18f);
                oval(c,0xff30213d,3.8f+j*.14f,2,.07f,.1f);
            }
            oval(c,0xfff19837,3.8f,2.16f,.06f,.09f);
            if(cameraX>18){
                fill(c,0xff155976,25.9f,-1.45f,28.1f,4.76f);
                fill(c,0xff248cb0,26,-1.45f,28,4.76f);
                for(int j=0;j<7;j++){
                    float xx=26.14f+j*.28f;
                    fill(c,j%2==0?0xff5dcee1:0xff99e4db,xx-.12f,-1.4f,xx+.12f,0);
                    oval(c,0xffddfff4,xx,.09f,.21f,.11f+.045f*(float)Math.sin(j+t*8));
                }
                for(int i=0;i<32;i++){
                    float y=(i*.39f+t*1.6f)%6-1.4f;
                    oval(c,i%2==0?0xffa4fbef:0xff67d9e3,26.12f+i*47%17*.1f,y,.115f,y<0?.36f:.035f);
                }
                for(int i=0;i<12;i++){
                    float x=25.8f+i*.2f,y=2.38f+.11f*(float)Math.sin(i*.27f)+.024f*(float)Math.sin(t*4+i);
                    fill(c,0xff663923,x,y-.45f,x+.2f,y+.46f);
                    fill(c,0xffe59752,x,y-.42f,x+.18f,y+.35f);
                    oval(c,0xff7c4634,x+.09f,y-.33f,.035f,.035f);
                }
                for(int j=0;j<2;j++){
                    float x=31+j*8;
                    oval(c,0xff418364,x,2.38f,1.27f,.26f);
                    fill(c,0xff603a2c,x-.72f,-3.6f,x+.72f,2.38f);
                    for(int i=0;i<7;i++)fill(c,i%2==0?0xff8a4c32:0xffa56336,x-.63f+i*.18f,-3.6f,x-.49f+i*.18f,2.32f);
                    for(int k=0;k<8;k++)oval(c,0xffd69750,x+(k%2==0?.26f:-.26f),2.1f-k*.36f,.18f,.08f);
                    for(int k=0;k<8;k++){
                        float xx=x-2.6f+k*.75f,yy=-3.6f+.42f*(float)Math.cos(k*2);
                        oval(c,0xff18564b,xx,yy,1.28f,1.17f);
                        oval(c,0xff408b4b,xx,yy-.32f,1.19f,1);
                        oval(c,0xff93bb49,xx-.18f,yy-.79f,.84f,.57f);
                    }
                }
                oval(c,0xff596676,36,.65f,1.29f,1.38f);
                oval(c,0xff28253e,36,.65f,.81f,1.04f);
                for(int i=0;i<5;i++){
                    float x=a.plank(i),y=2.38f-.92f*a.altitude(i);
                    if(i==4)cabin(c,x,y);
                    fill(c,0xff62372c,x-.9f,y,x+.9f,y+.28f);
                    for(int leaf=0;leaf<5;leaf++){
                        float xx=x-.83f+leaf*.38f;
                        oval(c,0xff397750,xx,y+.105f,.125f,.078f);
                    }
                    fill(c,i==2?0xffffca59:0xff9fce53,x-.94f,y-.055f,x+.94f,y+.08f);
                    for(int k=0;k<4;k++)oval(c,0xffb8753e,x-.71f+k*.45f,y+.17f,.12f,.044f);
                }
                float lx=a.logX();fill(c,0xff81402e,lx-.56f,3.36f,lx+.56f,3.82f);
                oval(c,0xffffbd74,lx+.55f,3.59f,.14f,.23f);
                oval(c,0xff904421,lx+.55f,3.59f+.11f*(float)Math.sin(t*9),.056f,.06f);
                for(int i=0;i<5;i++){
                    if((a.enemyMask&(1<<i))!=0||i==4&&!a.crest)continue;
                    float x=a.foes[i][0],y=a.foes[i][1]*DEPTH_SCALE;
                    if(i==4&&a.pulse()==0)oval(c,0xffff9960,45,2.38f,.55f,.15f);
                    if(i==4&&a.pulse()>0){
                        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.065f);p.setColor(0xffffb137);
                        float r=a.pulse();c.drawOval(45-r,2.38f-r*.34f,45+r,2.38f+r*.34f,p);
                        p.setStyle(Paint.Style.FILL);
                    }
                    oval(c,0xff496a4e,x,y,.43f,.1f);
                    if(i==1&&a.buried())continue;
                    c.save();c.translate(x,y-a.foeH(i)-.29f);
                    if(i==4){c.scale(1.75f+a.beat,1.75f-a.beat);fill(c,0xff4b283f,-.5f,-.71f,.5f,-.62f);fill(c,0xffff8158,-.5f,-.71f,-.5f+a.boss*.2f,-.62f);}
                    if(i==3)fill(c,0xfffcf9e4,-.01f,-5,.01f,0);
                    for(int j=-1;j<=1;j+=2){
                        if(i==0)oval(c,0xffe8feff,j*.3f,-.23f+.12f*(float)Math.sin(t*32),.25f,.16f);
                        if(i==3)for(int k=0;k<3;k++)oval(c,0xff3d264c,j*.4f,k*.15f-.12f,.17f,.045f);
                        if(i==4)oval(c,0xffffca52,j*.29f,-.3f,.11f,.24f);
                    }
                    oval(c,0xff38233a,0,0,.42f,.34f);
                    oval(c,i==0?0xffffb525:i==1?0xffb66849:i==2?0xff7496b1:i==3?0xff874077:a.stun>0?0xffffecc4:0xffd44537,0,-.04f,.37f,.29f);
                    if(i==2)fill(c,0xff364356,-.4f,-.19f,.4f,-.11f);
                    if(i==0)fill(c,0xff462a30,-.3f,.09f,.3f,.16f);
                    for(int j=-1;j<=1;j+=2){oval(c,0xffffecc6,j*.15f,-.02f,.095f,.1f);oval(c,0xff322035,j*.13f,0,.044f,.058f);}
                    if(i==1)oval(c,0xffffae94,0,.12f,.12f,.09f);
                    c.restore();
                }
            }
            if(a.crest&&!a.rescued){
                float fx=40.5f,fy=1.05f+.08f*(float)Math.sin(t*5);
                oval(c,0xff155466,fx,fy,.32f,.27f);
                oval(c,0xff65d8d1,fx-.04f,fy-.03f,.25f,.2f);
                oval(c,0xffffbf42,fx+.27f,fy,.14f,.065f);
                oval(c,0xff202438,fx+.12f,fy-.06f,.045f,.055f);
                oval(c,0xff37899a,fx-.24f,fy+.11f*(float)Math.sin(t*12),.19f,.12f);
            }
            if(a.shot>0){oval(c,0xff914421,a.sx,a.sz*DEPTH_SCALE-a.sh*.92f,.17f,.14f);oval(c,0xffffd24a,a.sx,a.sz*DEPTH_SCALE-a.sh*.92f,.125f,.1f);}
            for(int i=0;i<20;i++){
                float xx=(t*.42f+i*5.31f)%12-6,yy=(t*.69f+i*.87f)%7-5;
                oval(c,i%2==0?0xffffc648:0xff71a742,cameraX+xx+.24f*(float)Math.sin(i+t*2),cameraZ*.34f+yy-rise,.086f,.045f);
            }
            for(int i=-3;i<=3;i++){
                if(a.h>.1f||a.x>26&&a.x<28)break;float xx=a.x+i*.15f;
                oval(c,0xff5d9943,xx+.08f*(float)Math.sin(i+t*4),a.z*.34f+.12f,.038f,.07f+.045f*a.gait);
            }
            c.restore();
        }
        void room(Canvas c,float w,float h){
            c.drawColor(park.cave?0xff252644:0xff663e34);
            for(int i=0;i<12;i++)fill(c,park.cave?0xff394067:0xff87523e,i*w/12,0,(i+1)*w/12-3,h);
            oval(c,0xff392a38,w*.5f,h*.58f,w*.46f,h*.25f);
            oval(c,park.cave?0xff72ecd9:0xffffce62,w*.5f,h*.39f,dp(26),dp(26));
            p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(15));p.setColor(0xffffefc5);
            c.drawText(park.cave?"Cristal de protección":"El refugio del búho",w*.5f,h*.51f,p);
            p.setTextSize(dp(12));
            c.drawText(park.cave?"Tesoro recogido":"Reúne 5 bellotas y visita al búho",w*.5f,h*.57f,p);
            if(!park.cave)c.drawText("X · Doble salto    B · Pañuelo",w*.5f,h*.62f,p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        void parkArt(Canvas c){
            Forest a=park;
            float u=unit();
            c.save();c.translate(worldX(0),worldY(0));c.scale(u,u*DEPTH_SCALE);
            p.setShader(new LinearGradient(0,0,0,14,0xff65b494,0xffa6d576,Shader.TileMode.CLAMP));
            c.drawRect(0,0,48,14,p);p.setShader(null);
            float view=getWidth()/(2*u)+1.4f;
            for(int i=0;i<440;i++){
                float xx=(i*173%479)*.1f,zz=(i*83%137)*.1f;
                if(Math.abs(xx-cameraX)>view)continue;
                oval(c,0xff65ac69,xx,zz,.125f,.068f);
                if(i%4==0){
                    float shift=.046f*(float)Math.sin(a.clock*2+i);
                    oval(c,0xff477f4a,xx,zz-.19f,.032f,.21f);
                    oval(c,i%3==0?0xffffeb98:0xffffcad5,xx+shift,zz-.4f,.095f,.19f);
                    oval(c,0xffe98532,xx+shift,zz-.38f,.04f,.084f);
                }
            }
            for(int layer=0;layer<2;layer++)for(int i=0;i<=240;i++){
                float xx=i*.2f;if(Math.abs(xx-cameraX)>view)continue;
                float zz=xx<26?7-2.6f*(float)Math.cos((xx-5)*.37):7+1.35f*(float)Math.sin((xx-28)*.68);
                oval(c,layer==0?0xff94b55c:0xffe7c583,xx,zz,.69f,layer==0?1.09f:.89f);
                if(layer==1&&i%3==0)oval(c,0xffffdfa1,xx-.39f,zz+.62f,.13f,.069f);
            }
            for(int i=0;i<49;i++){
                if(Math.abs(i-cameraX)>view)continue;
                float y=i%3*.1f;c.save();c.scale(1,1.85f+.39f*(float)Math.sin(i*8));
                fill(c,0xff784933,i-.13f,y-1,i+.13f,y);
                oval(c,0xff266859,i,y-1,.72f,.96f);
                oval(c,i<10?0xff58a653:i<18?0xffec903d:0xff419685,i-.1f,y-1.24f,.62f,.78f);
                oval(c,i<10?0xff9ad758:i<18?0xffffc65a:0xff64b890,i-.2f,y-1.6f,.37f,.32f);
                oval(c,0xffffda69,i+.23f,y-1.1f,.10f,.14f);c.restore();
            }
            for(int j=0;j<3;j++){
                c.save();
                if(j==0)c.translate(0,14);
                else {c.translate(j==1?0:48,0);c.rotate(90);}
                int length=j==0?48:14;
                fill(c,0xff784530,0,-.09f,length,.09f);
                for(int k=0;k<=length;k++){
                    fill(c,0xffab7240,k-.08f,-.21f,k+.08f,.18f);
                    fill(c,0xffffda8e,k-.09f,-.22f,k+.09f,-.11f);
                }
                c.restore();
            }
            for(int row=0;row<12;row++)for(int k=0;k<48;k++){if(Math.abs(k-cameraX)>view||worldY(14+row*1.35f)>getHeight()+u)continue;
                float xx=k+.32f*(row%2),zz=15.35f+row*1.35f+.24f*(float)Math.sin(k*7.5+row);
                oval(c,0xff286456,xx,zz,.89f,1.4f);
                oval(c,0xff428465,xx,zz-.19f,.8f,1.16f);
                oval(c,0xff79ad62,xx-.2f,zz-.56f,.42f,.34f);
            }
            c.restore();wall(c);
            c.save();c.translate(worldX(0),worldY(0));c.scale(u,u);
            for(float[] g:a.gates){
                float x=g[0],y=g[1]*DEPTH_SCALE;
                oval(c,0xff48795d,x,y,.61f,.13f);
                oval(c,0xff503e80,x,y-.43f,.52f,.73f);
                oval(c,0xff75ffec,x,y-.43f,.44f,.65f);
                oval(c,0xff474693,x,y-.43f,.34f,.55f);
                for(int j=0;j<8;j++){double t=a.clock*2+j*.785;oval(c,0xffffefa8,x+.28f*(float)Math.cos(t),y-.43f+.41f*(float)Math.sin(t),.046f,.046f);}
            }
            for(float[] g:a.pads){
                float x=g[0],y=g[1]*DEPTH_SCALE;
                oval(c,0xff48795d,x,y,.61f,.13f);
                oval(c,0xff628952,x,y,.48f,.12f);
                fill(c,0xffffe8ae,x-.2f,y-.34f,x+.2f,y);
                oval(c,0xffad3539,x,y-.33f,.54f,.24f);
                oval(c,0xfffa5546,x,y-.39f,.53f,.24f);
                for(int j=-1;j<=1;j++)oval(c,0xffffecc8,x+j*.31f,y-.46f+j*j*.1f,.086f,.063f);
            }
            for(int i=0;i<a.nuts.length;i++)if((a.collected&(1<<i))==0){
                float x=a.nuts[i][0],y=a.nuts[i][1]*DEPTH_SCALE-.23f+.04f*(float)Math.sin(a.clock*4+i);
                double angle=a.clock*Math.PI*1.2+i*.73;
                float side=(float)Math.sin(angle),front=(float)Math.cos(angle);
                float width=(float)Math.sqrt(.23f+.77f*front*front);
                c.save();c.translate(x,y);c.scale(width,1);
                oval(c,0xff9a4f26,0,0,.17f,.21f);
                oval(c,front>0?0xffffbd30:0xffffa324,0,0,.14f,.18f);
                oval(c,0xffffda58,-.025f,0,.105f,.15f);
                oval(c,0xffffffe0,.095f*side,-.01f,.018f+.029f*Math.abs(front),.074f);
                oval(c,0xff804223,0,-.14f,.185f,.083f);
                oval(c,0xffad6032,0,-.164f,.154f,.046f);
                c.restore();
                oval(c,0xff623d24,x+.027f*side,y-.225f,.023f,.047f);
                oval(c,0xff347647,x+.087f*side,y-.26f,.025f+.057f*Math.abs(side),.036f);
            }
            for(int i=0;i<a.bugs.length;i++)if((a.kills&(1<<i))==0){
                float x=a.bx(i),y=a.bugs[i][1]*DEPTH_SCALE;
                oval(c,0xff657c55,x,y,.42f,.11f);
                for(int j=-1;j<=1;j++)oval(c,0xff362446,x+j*.24f,y-.05f,.09f,.077f);
                oval(c,0xff432c59,x,y-.26f,.39f,.27f);oval(c,0xffa04991,x,y-.32f,.35f,.22f);
                for(int j=-1;j<=1;j+=2){oval(c,0xffffe7a5,x+j*.14f,y-.22f,.093f,.10f);oval(c,0xff332142,x+j*.14f,y-.21f,.047f,.064f);}
            }
            if(a.dust>0)for(int j=0;j<12;j++){
                float t=1-a.dust/.42f;
                oval(c,0xffffe5b6,a.dx+(j%2==0?1:-1)*t*(.9f+j*.14f),a.dz*DEPTH_SCALE-t*(.3f+j%3*.15f),a.dust*.4f,a.dust*.32f);
            }
            float cx=22,cy=11*DEPTH_SCALE;
            fill(c,0xff734125,cx-.6f,cy-.79f,cx+.6f,cy);
            fill(c,0xffc87638,cx-.52f,cy-.72f,cx+.52f,cy-.06f);
            fill(c,0xffffcf55,cx-.6f,cy-.53f,cx+.6f,cy-.4f);
            fill(c,0xff613533,cx-.11f,cy-.53f,cx+.11f,cy-.28f);
            if(park.opened)for(int j=-4;j<=4;j++)oval(c,0xffffdf54,cx+j*.13f,cy-1.5f+j*j*.04f,.14f,.14f);
            for(int i=0;i<3;i++)if((a.mask&(1<<i))==0){
                float[] g=a.goals[i];float x=g[0],y=g[1]*DEPTH_SCALE-g[2]*verticalScale()/u-.44f+.06f*(float)Math.sin(a.clock*3);
                fill(c,0xff985326,x-.08f,y,x+.08f,y+.43f);fill(c,0xffffd446,x-.05f,y,x+.05f,y+.4f);
                fill(c,0xffffd446,x,y+.27f,x+.19f,y+.39f);
                oval(c,0xffad6527,x,y,.24f,.24f);oval(c,0xffffe255,x,y,.2f,.2f);oval(c,0xff9b542b,x,y,.09f,.09f);
            }
            if(a.safe>0&&a.h<.2f)oval(c,a.blink>0?0xffe65242:0xffffdf72,a.x,a.z*DEPTH_SCALE,.66f,.18f);
            c.restore();
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<10||h<10)return;

            int next=(int)(unit()*2.1f);
            if(next!=petSize){petSize=next;squirrel.layout(0,0,next,next);}
            float day=.5f+.5f*(float)Math.cos(world.clock*Math.PI/50);
            p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,h*.53f,Color.rgb(53+(int)(101*day),64+(int)(147*day),107+(int)(113*day)),Color.rgb(112+(int)(143*day),98+(int)(139*day),147+(int)(50*day)),Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            p.setColor(day>.4f?0xffffedb1:0xffe2efff);c.drawCircle(w*.82f,h*(.12f+.12f*(1-day)),Math.min(w,h)*.085f,p);
            if(day<.45f)for(int j=0;j<42;j++){
                float radius=(.45f-day)*dp(3)*(1+.4f*(float)Math.sin(j+world.clock*3));
                oval(c,0xfffff7cb,(j*137%101)*.01f*w,(j*17%32)*.01f*h,radius,radius);
            }
            float drift=unit()*(.38f*(float)Math.sin(world.clock*.09)-.06f*(cameraX-20));
            cloud(c,w*.23f+drift,h*.20f,w*.10f);cloud(c,w*.72f+drift*.55f,h*.26f,w*.085f);
            hill(c,0xff97c7ae,h*.40f,h*.12f,h*.015f);
            hill(c,0xff71a98d,h*.45f,h*.075f,h*.025f);
            fill(c,0xff548f65,0,Math.max(0,worldY(0)),w,h);
            if(park.inside){room(c,w,h);return;}
            parkArt(c);woods(c);
            float gx=worldX(world.x),gy=worldY(world.z),alt=verticalScale()*world.h;
            float rim=park.tree?park.treeGrip:park.edge();
            float plant=Math.min(1,rim*1.65f);if(world.state==PlaygroundPhysics.State.FREEFALL&&world.h>=Park.WALL_HEIGHT)plant=Math.max(0,1-world.airTime*6);
            float top=worldY(PlaygroundPhysics.WALL_FRONT)-verticalScale()*PlaygroundPhysics.WALL_HEIGHT;
            if(park.tree){top=worldY(7)-verticalScale()*2.7f;plant=0;}
            gy-=plant*(unit()*.1564f+dp(5));
            float shadow=petSize*(.18f-.055f*Math.min(1,world.h));
            float sy=park.branch>=0?gy-alt:rim>.65f?top-dp(4):worldY(world.z);
            if(!park.tree&&park.h>0&&park.x>29)for(int j=4;j>=0;j--)if(Math.abs(park.x-park.plank(j))<.88f&&Math.abs(park.z-7)<.82f&&park.h>=park.altitude(j)){sy=worldY(7)-verticalScale()*park.altitude(j);break;}
            p.setColor(rim>.65f||park.branch>=0?0xff97643b:0xff799c69);c.drawOval(gx-shadow,sy-dp(4),gx+shadow,sy+dp(7),p);
            pose.heading=world.state==PlaygroundPhysics.State.CLIMB?world.heading-rim*.36f:world.heading;
            squirrel.rim=rim;squirrel.inertia=(park.drag-park.vx)*.105f;
            pose.heading+=park.spin*17.4533f;
            squirrel.balance=park.branch<0?0:Math.min(1,Math.max(0,(Math.abs(park.x-park.plank(park.branch))-.52f)*3));
            pose.heading+=squirrel.balance*.18f*(float)Math.sin(world.clock*8);
            squirrel.fall=Math.min(1,Math.max(0,(1-world.vy)*.38f));
            squirrel.handLevel=(gy-alt-top)*3.6f/petSize;
            pose.phase=world.phase;pose.gait=world.gait;pose.animationClock=world.clock;
            pose.landing=Math.max(park.slide>0?.87f:0,world.landing*(.44f+park.impact*.56f));pose.climbPose=world.state==PlaygroundPhysics.State.CLIMB?1-Math.max(0,(rim-.65f)/.35f):0;
            pose.activity=world.state==PlaygroundPhysics.State.CHUTE||world.canopy>.001f?MotionController.Activity.PARACHUTE:MotionController.Activity.NONE;
            pose.scene=world.state==PlaygroundPhysics.State.CHUTE?MotionController.Scene.PARACHUTE_DROP:MotionController.Scene.PARACHUTE_LAND;
            pose.parachute=world.canopy;squirrel.externalAirPose=(world.state==PlaygroundPhysics.State.JUMP||world.state==PlaygroundPhysics.State.FREEFALL)?1:0;
            if(park.spin>0){
                p.setStyle(Paint.Style.STROKE);p.setColor(0xffffed9b);p.setStrokeWidth(unit()*.065f);
                c.drawArc(gx-unit(),gy-alt-unit()*.68f,gx+unit(),gy-alt,park.spin*1000,225,false,p);
                p.setStyle(Paint.Style.FILL);
            }
            if(park.flash>0||park.shield>0||park.blink>0){
                for(int i=0;i<10;i++){
                    double a=i*.628+world.clock*3;float r=unit()*(park.flash>0?1.5f-park.flash*2:.83f);
                    oval(c,park.blink>0?0xffea5446:park.flash>0?0xffffe369:0xff88ffff,gx+r*(float)Math.cos(a),gy-alt-unit()*.61f+r*(float)Math.sin(a),dp(2),dp(2));
                }
            }
            c.save();if(park.roll>0)c.rotate(360*park.roll/.48f,gx,gy-alt-unit()*.63f);c.translate(gx-petSize/2f,gy-alt-petSize+dp(1));squirrel.draw(c);c.restore();
            if((park.pack&2)!=0){
                float scarfY=gy-alt-unit()*.72f;
                for(int i=1;i<8;i++)oval(c,0xffc72b41,gx-i*unit()*.068f*(float)Math.sin(pose.heading),scarfY+i*unit()*.021f+unit()*.04f*(float)Math.sin(i+world.clock*8),unit()*.067f,unit()*.054f);
                oval(c,0xffec3646,gx,scarfY,unit()*.24f,unit()*.07f);
            }
        }
    }
}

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
    Button swipe,thrower,sound,lowKey;
    float cameraX=5,cameraZ=4.4f,rise,saveTimer;
    boolean paused;
    void pauseMenu(){
        if(paused)return;
        paused=true;stick.reset();park.crouch(false);save();if(track!=null)track.pause();
        Forest a=park;
        String objective=a.won?"Has vencido al guardián":a.crest?"Salta las ondas del guardián y ataca entre golpes":a.opened?"Cruza el puente y entra en el santuario del este.":a.keys==3?"Abre el cofre del sureste":"Recorre el valle en busca de las tres llaves";
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
          .setTitle("La senda del arce")
          .setMessage(objective+"\n\n"+a.keys+"/3 llaves     "+a.coins+"/20 bellotas\n"+a.money()+" para gastar  ·  "+a.ammo+" disparos\n\nDesliza a la izquierda de la pantalla para moverte. Mantén el salto para llegar más alto.\n\nA · Saltar o interactuar\nX · Katana    B · Disparar\nY · Agacharse o rodar en movimiento")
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
        int bars=0;for(int i=0;i<10;i++)bars|=a.health[i]<<(3*i);
        getSharedPreferences("forest22",0).edit().putInt("bars25",bars).putBoolean("mute",muted)
          .putInt("nuts",a.collected).putInt("keys",a.mask).putInt("kills",a.kills).putInt("foes",a.enemyMask)
          .putInt("pack",a.pack).putInt("spent",a.spent).putInt("hp",a.hp).putInt("ammo",a.ammo).putInt("boss",a.boss)
          .putBoolean("rescued",a.rescued).putBoolean("found",a.found).putBoolean("mission",a.mission).putBoolean("crest",a.crest).putBoolean("open",a.opened)
          .putFloat("shield",a.shield).putInt("armor",a.armor).putFloat("x",a.x).putFloat("z",a.z).putInt("branch",a.branch).apply();
    }
    void restore(){
        android.content.SharedPreferences p=getSharedPreferences("forest22",0);Forest a=park;
        int bars=p.getInt("bars25",-1);if(bars>=0)for(int i=0;i<10;i++)a.health[i]=(bars>>(3*i))&7;
        muted=p.getBoolean("mute",false);a.collected=p.getInt("nuts",0);a.coins=Integer.bitCount(a.collected);
        a.mask=p.getInt("keys",0);a.keys=Integer.bitCount(a.mask);a.kills=p.getInt("kills",0);a.enemyMask=p.getInt("foes",0);
        a.pack=p.getInt("pack",0);a.spent=p.getInt("spent",0);a.hp=p.getInt("hp",3);a.over=a.hp==0;
        a.ammo=p.getInt("ammo",8);a.boss=p.getInt("boss",5);a.won=a.boss==0;
        a.rescued=p.getBoolean("rescued",false);a.found=p.getBoolean("found",false);a.mission=p.getBoolean("mission",false);a.crest=p.getBoolean("crest",false);a.opened=p.getBoolean("open",false);
        a.x=p.getFloat("x",5);a.z=p.getFloat("z",4.4f);a.branch=p.getInt("branch",-1);
        if(a.branch>=0){a.x=a.crest?39:31;a.z=a.crest?9:7;a.h=0;a.branch=-1;}
        cameraX=a.x;cameraZ=a.z;rise=Math.max(0,a.h-1.6f);a.safe=1;a.shield=p.getFloat("shield",0);a.armor=p.getInt("armor",2);a.locked=true;
    }
    void controls(boolean gamepad){
        pad=gamepad;int vis=pad?View.GONE:View.VISIBLE;
        stick.setVisibility(vis);action.setVisibility(vis);swipe.setVisibility(vis);thrower.setVisibility(vis);lowKey.setVisibility(vis);
    }
    void detect(){
        for(int id:InputDevice.getDeviceIds()){
            InputDevice device=InputDevice.getDevice(id);
            if(device!=null&&device.supportsSource(InputDevice.SOURCE_GAMEPAD)){controls(true);return;}
        }
        if(pad){controls(false);park.crouch(false);park.input(0,0);}
    }
    void strike(){if(park.inside&&!park.cave)park.buy(1);else park.attack();}
    void shoot(){if(park.inside&&!park.cave)park.buy(2);else park.fire();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        if(k==KeyEvent.KEYCODE_BUTTON_Y){if(e.getRepeatCount()==0)park.crouch(e.getAction()==KeyEvent.ACTION_DOWN);return true;}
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
            if(a.event==4)stage.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            a.event=0;
        }
        boolean shop=a.inside&&!a.cave;
        String t=shop?((a.pack&1)!=0?"Doble ✓":"Doble · 4"):"Katana",b=shop?((a.pack&2)!=0?"Pañuelo ✓":"Pañuelo · 2"):"Tiro · "+a.ammo;
        boolean active=!a.over&&!a.won&&!(a.inside&&a.cave);lowKey.setEnabled(active&&!a.inside);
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
        hint=new TextView(this);hint.setTextSize(13);hint.setTextColor(0xfff9e7c7);hint.setGravity(Gravity.CENTER);
        GradientDrawable hbg=new GradientDrawable();hbg.setColor(0xff262220);hbg.setCornerRadius(dp(6));hbg.setStroke(dp(1),0xffbd9458);hint.setBackground(hbg);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(dp(264),dp(46),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        hp.topMargin=getResources().getDisplayMetrics().widthPixels>getResources().getDisplayMetrics().heightPixels?dp(12):dp(70);root.addView(hint,hp);
        stick=new Stick(this);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(Math.min(dp(245),getResources().getDisplayMetrics().widthPixels/2),dp(205),Gravity.BOTTOM|Gravity.LEFT);
        sp.setMargins(0,0,0,0);root.addView(stick,sp);
        action=button("Saltar");action.setPadding(0,0,0,0);action.setTextColor(0xffffefd8);action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffa52a1c));FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(dp(100),dp(60),Gravity.BOTTOM|Gravity.RIGHT);
        ap.setMargins(0,0,dp(15),dp(37));root.addView(action,ap);PressAction.bind(action,park::press);
        action.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)v.performClick();
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)park.release();
            return true;
        });
        swipe=add(root,"Katana",122,38,74);thrower=add(root,"Tiro",24,103,94);
        lowKey=add(root,"Agachar",122,103,74);
        lowKey.setOnTouchListener((v,e)->{int k=e.getActionMasked();if(k==0)park.crouch(true);if(k==1||k==3)park.crouch(false);return true;});
        PressAction.bind(swipe,this::strike);PressAction.bind(thrower,this::shoot);
        sound=button("♪ On");sound.setPadding(0,0,0,0);
        FrameLayout.LayoutParams audioParams=new FrameLayout.LayoutParams(dp(72),dp(44),Gravity.TOP|Gravity.RIGHT);
        audioParams.setMargins(0,dp(20),dp(12),0);root.addView(sound,audioParams);
        sound.setOnClickListener(v->{muted=!muted;music();});
        restore();audio();detect();setContentView(root);
    }
    private Button button(String text){
        Button b=new Button(this);b.setText(text);b.setTextSize(14);b.setTextColor(Color.WHITE);b.setAllCaps(false);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff282320);bg.setStroke(dp(1),0xffb99258);bg.setCornerRadius(dp(10));b.setBackground(bg);
        return b;
    }
    @Override protected void onResume(){super.onResume();music();detect();running=true;lastFrame=android.os.SystemClock.uptimeMillis();stage.postOnAnimation(frame);}
    @Override protected void onPause(){park.crouch(false);save();if(track!=null)track.pause();running=false;if(stage!=null)stage.removeCallbacks(frame);world.input(0,0);if(stick!=null)stick.reset();super.onPause();}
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
            p.setColor(0xff302a26);c.drawCircle(originX,originZ,dp(23),p);
            p.setColor(0xffffdf88);c.drawCircle(originX+x*dp(19),originZ+z*dp(19),dp(10),p);
        }
    }
    private final class Stage extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);final Path path=new Path();

        final Bitmap mountains=BitmapFactory.decodeResource(getResources(),R.drawable.valle);
        final RectF sky=new RectF();
        int petSize;
        Stage(Context c){super(c);pose.manual=true;pose.x=.5f;pose.y=1;}
        float DEPTH_SCALE=.18f;
        float unit(){return Math.min(getWidth()/6.65f,getHeight()/6.8f);}
        float worldX(float x){return getWidth()*.5f+(x-Math.max(3,Math.min(45,cameraX)))*unit();}
        float worldY(float z){return getHeight()*.53f+z*unit()*DEPTH_SCALE+rise*verticalScale()*.42f;}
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
        final Bitmap[] sheets={BitmapFactory.decodeResource(getResources(),R.drawable.ink),BitmapFactory.decodeResource(getResources(),R.drawable.land),BitmapFactory.decodeResource(getResources(),R.drawable.hero),BitmapFactory.decodeResource(getResources(),R.drawable.turn),BitmapFactory.decodeResource(getResources(),R.drawable.run),BitmapFactory.decodeResource(getResources(),R.drawable.climb),BitmapFactory.decodeResource(getResources(),R.drawable.slash),BitmapFactory.decodeResource(getResources(),R.drawable.grip)};
        final Rect cell=new Rect();
        final RectF dest=new RectF();
        void stamp(Canvas c,int n,float x,float y,float w,float h){
            int l=n%4*192,t=(n/4%4)*192;
            cell.set(l,t,l+192,t+192);dest.set(x-w/2,y-h/2,x+w/2,y+h/2);
            p.setShader(null);p.setStyle(Paint.Style.FILL);p.setFilterBitmap(true);
            c.drawBitmap(sheets[n/16],cell,dest,p);
        }
        final int[] soles={184,176,178,171,170,187,152,166,171,185,187,168,187,187,187,176,187,187,187,187,187,187,187,187,187,187,187,187,187,174,187,172};
        void fighter(Canvas c,float x,float y,float rim){
            Forest a=park;
            float dir=a.spin>0?a.blade:a.walkAngle;
            float face=Math.sin(dir)<0?-1:1;
            float angle=(float)Math.acos(Math.cos(dir));
            int step=((int)(a.runPhase*1.6f))%4;
            int id=32;
            float size=1.76f,bob=.017f*(float)Math.sin(a.clock*4),twist=0,advance=0;
            if(angle<1.17f||angle>1.97f){
                id=48+(angle<.4f?0:angle<1.17f?1:angle<2.74f?2:3);
                if(a.gait>.2f)id+=step==0?4:step==2?8:0;
                if(id%4==0||id%4==3)face=1;
            }else if(a.gait>.18f){
                id=64+(int)(a.runPhase*.97f)%8;
                bob=step%2==1?.17f:.085f;
            }
            if(a.duck>0){id=a.duck>.65f?61:60;bob=.13f*a.duck;}
            if(a.landing>.25f&&a.state==PlaygroundPhysics.State.GROUND){id=79;bob=.14f;}
            if(a.state==PlaygroundPhysics.State.JUMP||a.state==PlaygroundPhysics.State.FREEFALL)id=a.airTime<.042f?72:a.airTime<.084f?73:a.vy>2?74:a.vy>.55f?75:a.vy>-.7f?76:a.vy>-2.4f?77:78;
            if(a.state==PlaygroundPhysics.State.CLIMB){
                id=rim>0?88+Forest.mantleFrame(rim):112+Forest.gripFrame(a.h);
                face=1;
                if(rim>0&&a.tree)advance=Forest.gripOffset(rim);
            }
            if(a.state==PlaygroundPhysics.State.CHUTE){
                id=46;float k=a.canopy;
                for(int j=-1;j<=1;j+=2){
                    p.setColor(0xff35231c);p.setStrokeWidth(.025f);c.drawLine(j*.25f,-1.34f,j*.95f*k,-2.14f,p);
                }
                stamp(c,30,0,-1.91f,2.52f*k,1.67f*k);
            }
            if(a.roll>0||a.tumble>0){
                float phase=1-(a.tumble>0?a.tumble/.42f:a.roll/.48f);
                id=104+Math.min(7,Math.max(0,(int)(phase*8)));
                size=1.48f;
            }
            c.save();c.scale(face,1);
            if(a.spin>0){
                float q=1-a.spin/.42f;
                id=q<.286f?96+Math.min(3,(int)(q*14)):q<.655f?100+(int)((q-.286f)*8):q<.88f?103:96;
                advance=.22f*(float)Math.sin(Math.PI*q);
                size=id==101?2.35f:id==102?2.05f:1.76f;
                if(a.active()){
                    p.setStyle(Paint.Style.STROKE);p.setColor(0xff971e14);p.setStrokeWidth(.069f);
                    float sweep=(.30f-a.spin)/.155f;
                    c.drawArc(-1.16f,-1.88f,1.56f,.44f,-117+106*sweep,89,false,p);
                    p.setColor(0xffffecbc);p.setStrokeWidth(.031f);
                    c.drawArc(-1.12f,-1.84f,1.52f,.40f,-118+106*sweep,88,false,p);
                }
            }
            if(a.blink>.1f)twist=-27*(a.blink-.1f)/.3f;
            float ground=id>=64?-size*.5f:size*(.5f-soles[id-32]/192f);
            float motion=id==34?-.095f:id==32?bob:0;
            c.translate(advance,ground+motion);c.rotate(twist);
            stamp(c,id,0,0,size,size);
            if((a.pack&2)!=0&&id==32)stamp(c,10,-.084f,.09f,.19f,.19f);
            c.restore();
        }
        void monsters(Canvas c,boolean front){
            Forest a=park;
            for(int i=0;i<Forest.COUNT;i++){
                if(a.gone(i)||(a.mobZ(i)>a.z+.08f)!=front)continue;
                float x=a.mobX(i),z=a.mobZ(i)*DEPTH_SCALE,y=z-.92f*a.mobY(i);
                if(Math.abs(x-cameraX)>10)continue;
                float size=i==10?2.05f:i<6?1.18f:1.14f;
                int id=i<6?0:i==8?7:i==9?3:i==10?4:i==6?1:2;
                float base=i<6?.32f:i==8?.36f:.46f;
                oval(c,0xff816f58,x,z,size*.39f,.075f);
                if(i==9)fill(c,0xff443731,x-.01f,-5,x+.01f,y-.28f);
                c.save();c.translate(x,y-size*base);c.scale(x<a.x?-1:1,1);
                c.rotate(a.recoil[i]*105+3*(float)Math.sin(a.clock*10+i));
                stamp(c,id,0,0,size,size);c.restore();
                if(a.life(i)<a.maxLife(i)||i==10||a.range(x,a.mobZ(i))<2.7f){
                    float w=i==10?1.48f:.91f,top=y-2*base*size-.22f;
                    fill(c,0xff2a1c17,x-w/2-.025f,top-.026f,x+w/2+.025f,top+.085f);
                    for(int j=0;j<a.life(i);j++)fill(c,a.recoil[i]>0?0xffffe39b:0xffe44529,x-w/2+w*j/a.maxLife(i),top,x-w/2+w*(j+1)/a.maxLife(i)-.016f,top+.06f);
                }
            }
            if(front&&a.sparks>0)for(int j=0;j<11;j++){
                float len=(.21f-a.sparks)*(j%3+2),vx=(float)Math.cos(j*2.4),vy=(float)Math.sin(j*2.4),y=a.hitZ*DEPTH_SCALE-a.hitH+4.9f*(.19f-a.sparks)*(.19f-a.sparks);
                p.setColor(j%2==0?0xffffecb0:0xffb52c16);p.setStrokeWidth(.04f);
                c.drawLine(a.hitX+vx*len*.52f,y+vy*len*.52f,a.hitX+vx*len,y+vy*len,p);
            }
        }
        void oval(Canvas c,int color,float x,float y,float a,float b){
            p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawOval(x-a,y-b,x+a,y+b,p);
        }
        void cabin(Canvas c,float x,float y){stamp(c,12,x,y-.92f,2.35f,2.1f);}
        void woods(Canvas c){
            Forest a=park;float t=a.clock;
            c.save();c.translate(worldX(0),worldY(0));c.scale(unit(),unit());
            cabin(c,3,7*DEPTH_SCALE);
            stamp(c,5,3.98f,7*DEPTH_SCALE-.4f,1,1);
            if(cameraX>18){
                float mid=7*DEPTH_SCALE;
                fill(c,0xff546970,26,0,28,14*DEPTH_SCALE);
                for(int i=0;i<32;i++){
                    float y=(i*.39f+t*1.6f)%14*DEPTH_SCALE;
                    oval(c,i%2==0?0xfff0ecdd:0xff9aafaf,26.12f+i*47%17*.1f,y,.115f,.023f);
                }
                stamp(c,21,27,-.67f,3.2f,2.5f);
                stamp(c,20,27,mid,2.8f,9.3f*DEPTH_SCALE);
                stamp(c,15,31,2*DEPTH_SCALE-1.82f,4.6f,4.1f);
                stamp(c,17,31,2*DEPTH_SCALE-2.7f*.92f+.16f,2,1.63f);
                stamp(c,14,36,2*DEPTH_SCALE-.97f,2.6f,2.18f);
                cabin(c,39,9*DEPTH_SCALE);
                stamp(c,22,a.logX(),11*DEPTH_SCALE-.22f,1.32f,1.32f);
                if(a.crest&&!a.won){
                    int i=4;
                    if(i==4&&a.pulse()==0)oval(c,0xffff9960,45,mid,.55f,.15f);
                    if(i==4&&a.pulse()>0){
                        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.065f);p.setColor(0xffffb137);
                        float r=a.pulse();c.drawOval(45-r,mid-r*DEPTH_SCALE,45+r,mid+r*DEPTH_SCALE,p);
                        p.setStyle(Paint.Style.FILL);
                    }
                }
            }
            if(a.crest&&!a.rescued)stamp(c,6,40.5f,4*DEPTH_SCALE-.39f+.08f*(float)Math.sin(t*5),1.25f,1.25f);
            monsters(c,false);
            if(a.shot>0){oval(c,0xff914421,a.sx,a.sz*DEPTH_SCALE-a.sh*.92f,.17f,.14f);oval(c,0xffffd24a,a.sx,a.sz*DEPTH_SCALE-a.sh*.92f,.125f,.1f);}
            for(int i=0;i<20;i++){
                float xx=(t*.42f+i*5.31f)%12-6,yy=(t*.69f+i*.87f)%7-5;
                c.save();c.translate(cameraX+xx+.24f*(float)Math.sin(i+t*2),cameraZ*DEPTH_SCALE+yy-rise);
                c.rotate(i*137+t*60);p.setColor(i%2==0?0xffb32a19:0xff821811);
                path.reset();path.moveTo(0,.1f);
                for(int l=-2;l<=2;l++){path.lineTo(l*.064f,Math.abs(l)*.058f-.14f);path.lineTo(l*.039f+.014f,-.016f);}
                path.close();c.drawPath(path,p);c.restore();
            }
            c.restore();
        }
        void room(Canvas c,float w,float h){
            c.drawColor(park.cave?0xff2b2524:0xff663e34);
            for(int i=0;i<12;i++)fill(c,park.cave?0xff53463f:0xff87523e,i*w/12,0,(i+1)*w/12-3,h);
            oval(c,0xff392a38,w*.5f,h*.58f,w*.46f,h*.25f);
            stamp(c,park.cave?8:5,w*.5f,h*.35f,h*.24f,h*.24f);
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
            c.save();c.translate(worldX(0),worldY(0));c.scale(u,u);
            for(float[] g:a.gates){
                float x=g[0],y=g[1]*DEPTH_SCALE;
                stamp(c,13,x,y-.83f,1.96f,1.96f);
                for(int j=0;j<8;j++){double t=a.clock*2+j*.785;oval(c,0xffffefa8,x+.28f*(float)Math.cos(t),y-.53f+.41f*(float)Math.sin(t),.046f,.046f);}
            }
            for(float[] g:a.pads)stamp(c,11,g[0],g[1]*DEPTH_SCALE-.33f,1.04f,.93f);
            for(int i=0;i<a.nuts.length;i++)if((a.collected&(1<<i))==0){
                float x=a.nuts[i][0],y=a.nuts[i][1]*DEPTH_SCALE-.28f+.04f*(float)Math.sin(a.clock*4+i);
                double angle=a.clock*Math.PI*1.2+i*.73;
                c.save();c.translate(x,y);c.scale((float)Math.cos(angle)<0?-1:1,1);
                stamp(c,10,0,0,.58f*(.36f+.64f*Math.abs((float)Math.cos(angle))),.53f);c.restore();
            }
            if(a.dust>0)for(int j=0;j<12;j++){
                float t=1-a.dust/.42f;
                oval(c,0xffffe5b6,a.dx+(j%2==0?1:-1)*t*(.9f+j*.14f),a.dz*DEPTH_SCALE-t*(.3f+j%3*.15f),a.dust*.4f,a.dust*.32f);
            }
            float cx=22,cy=11*DEPTH_SCALE;
            stamp(c,8,cx,cy-.41f,1.34f,1.34f);
            if(park.opened)for(int j=-3;j<=3;j++)oval(c,0xfffff5bb,cx+j*.125f,cy-1.08f+.09f*(float)Math.sin(a.clock*3+j),.038f,.038f);
            for(int i=0;i<3;i++)if((a.mask&(1<<i))==0){
                float[] g=a.goals[i];float x=g[0],y=g[1]*DEPTH_SCALE-g[2]*verticalScale()/u-.44f+.06f*(float)Math.sin(a.clock*3);
                stamp(c,9,x,y,.91f,.91f);
            }
            if(a.safe>0&&a.h<.2f)oval(c,a.blink>0?0xffe65242:0xffffdf72,a.x,a.z*DEPTH_SCALE,.66f,.18f);
            c.restore();
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<10||h<10)return;

            int next=(int)(unit()*2.48f);
            petSize=next;
            DEPTH_SCALE=h*.33f/(14*unit());
            float bw=Math.max(w,h*3f);
            float offset=-(bw-w)*(.18f+.53f*cameraX/48);
            sky.set(offset,0,offset+bw,h);
            p.setShader(null);p.setStyle(Paint.Style.FILL);p.setFilterBitmap(true);
            c.drawBitmap(mountains,null,sky,p);
            if(park.inside){room(c,w,h);return;}
            parkArt(c);woods(c);
            float gx=worldX(world.x),gy=worldY(world.z),alt=verticalScale()*world.h;
            float rim=park.tree?park.treeGrip:park.edge();
            float plant=Math.min(1,rim*1.65f);if(world.state==PlaygroundPhysics.State.FREEFALL&&world.h>=Park.WALL_HEIGHT)plant=Math.max(0,1-world.airTime*6);
            float top=worldY(PlaygroundPhysics.WALL_FRONT)-verticalScale()*PlaygroundPhysics.WALL_HEIGHT;
            if(park.tree){top=worldY(2)-verticalScale()*2.7f;plant=0;}
            gy-=plant*(unit()*.1564f+dp(5));
            float shadow=petSize*(.18f-.055f*Math.min(1,world.h));
            float sy=park.branch>=0?gy-alt:rim>.65f?top-dp(4):worldY(world.z);
            if(!park.tree&&park.h>0&&park.x>29)for(int j=park.limbs.length-1;j>=0;j--)if(Math.abs(park.x-park.plank(j))<.88f&&Math.abs(park.z-2)<.82f&&park.h>=park.altitude(j)){sy=worldY(2)-verticalScale()*park.altitude(j);break;}
            p.setColor(rim>.65f||park.branch>=0?0xff97643b:0xff978368);c.drawOval(gx-shadow,sy-unit()*.055f,gx+shadow,sy+unit()*.06f,p);
            c.save();c.translate(gx,gy-alt);c.scale(unit(),unit());fighter(c,gx,gy,rim);c.restore();
            c.save();c.translate(worldX(0),worldY(0));c.scale(unit(),unit());monsters(c,true);c.restore();
            if(park.flash>0||park.shield>0||park.blink>0){
                for(int i=0;i<10;i++){
                    double a=i*.628+world.clock*3;float r=unit()*(park.flash>0?1.5f-park.flash*2:.83f);
                    oval(c,park.blink>0?0xffea5446:park.flash>0?0xffffe369:0xff88ffff,gx+r*(float)Math.cos(a),gy-alt-unit()*.61f+r*(float)Math.sin(a),dp(2),dp(2));
                }
            }
        }
    }
}

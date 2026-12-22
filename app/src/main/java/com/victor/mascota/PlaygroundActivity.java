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
    private PlaygroundPhysics world;private Trail trail;private Quest quest;
    private final MotionController pose=new MotionController(new Random(117));
    private Stage stage;private Stick stick;private Button action;private TextView hint;
    private boolean running;
    private long lastFrame;
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private final Runnable frame=new Runnable(){
        public void run(){
            if(!running||stage==null)return;
            long now=android.os.SystemClock.uptimeMillis();
            float dt=Math.min(.05f,(now-lastFrame)/1000f);lastFrame=now;
            world.tick(dt);
            String label,text;
            switch(world.state){
                case CLIMB:label="Lanzarse";text=world.h>=PlaygroundPhysics.WALL_HEIGHT?"En la cima · Baja o lánzate":"Mueve el joystick o suelta para parar";break;
                case FREEFALL:label="Abrir";text="Pulsa Abrir para desplegar el paracaídas";break;
                case CHUTE:label="Planeando";text="Dirige el vuelo con el joystick";break;
                case JUMP:label="Saltando";text="Dirige el salto con el joystick";break;
                default:label=world.nearWall()?"Trepar":"Saltar";text=world.nearWall()?"Pulsa Trepar para agarrarte":"Acércate a la pared para trepar";
            }
            if(trail!=null){
                if(world.state==PlaygroundPhysics.State.GROUND){label="Saltar";text=world.h>0?"Salta para cruzar":"Salta contra una pared para agarrarte";}
                if(world.state==PlaygroundPhysics.State.CLIMB)text=trail.summit()?"Lánzate para cruzar o baja":"Sube o baja · Suelta para parar";
                if(world.state==PlaygroundPhysics.State.JUMP)text="Dirige el salto hacia la pared";
            }
            if(quest!=null){
                text=Quest.names[quest.level]+"   "+("♥♥♥".substring(0,quest.hearts))+"   •   "+quest.score+" puntos";
                if(quest.failed){label="Reintentar";text="Sin vidas · "+quest.score+" puntos";}
                if(quest.cleared){label="Siguiente";text="¡Ruta completada! · "+quest.score+" puntos";}
                if(quest.finished){label="Repetir";text="¡Bosque salvado! · "+quest.score+" puntos";}
            }
            if(!label.contentEquals(action.getText()))action.setText(label);
            action.setEnabled(world.state!=PlaygroundPhysics.State.JUMP&&world.state!=PlaygroundPhysics.State.CHUTE);
            if(!text.contentEquals(hint.getText()))hint.setText(text);
            stage.invalidate();stage.postOnAnimation(this);
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        if(getIntent().getBooleanExtra("quest",false))world=trail=quest=new Quest();else if(getIntent().getBooleanExtra("trail",false))world=trail=new Trail();else world=new PlaygroundPhysics();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        FrameLayout root=new FrameLayout(this);
        stage=new Stage(this);root.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        Button back=button("‹  Escritorio");
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(124),dp(44),Gravity.TOP|Gravity.LEFT);bp.setMargins(dp(15),dp(20),0,0);
        root.addView(back,bp);back.setOnClickListener(v->finish());
        hint=new TextView(this);hint.setTextSize(13);hint.setTextColor(0xff284f4b);hint.setGravity(Gravity.CENTER);
        GradientDrawable hbg=new GradientDrawable();hbg.setColor(0xfffff9e8);hbg.setCornerRadius(dp(18));hint.setBackground(hbg);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(dp(264),dp(46),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        hp.topMargin=getResources().getDisplayMetrics().widthPixels>getResources().getDisplayMetrics().heightPixels?dp(12):dp(70);root.addView(hint,hp);
        stick=new Stick(this);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(dp(128),dp(128),Gravity.BOTTOM|Gravity.LEFT);
        sp.setMargins(dp(16),0,0,dp(22));root.addView(stick,sp);
        action=button("Saltar");FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(dp(105),dp(60),Gravity.BOTTOM|Gravity.RIGHT);
        ap.setMargins(0,0,dp(20),dp(37));root.addView(action,ap);PressAction.bind(action, () -> world.action());
        setContentView(root);
    }
    private Button button(String text){
        Button b=new Button(this);b.setText(text);b.setTextSize(14);b.setTextColor(Color.WHITE);b.setAllCaps(false);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff2b615b);bg.setStroke(dp(1),0xffdaeaba);bg.setCornerRadius(dp(24));b.setBackground(bg);
        return b;
    }
    @Override protected void onResume(){super.onResume();running=true;lastFrame=android.os.SystemClock.uptimeMillis();stage.postOnAnimation(frame);}
    @Override protected void onPause(){running=false;if(stage!=null)stage.removeCallbacks(frame);world.input(0,0);if(stick!=null)stick.reset();super.onPause();}
    private final class Stick extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float x,z;int pointer=-1;
        Stick(Context c){super(c);setContentDescription("Joystick de cuatro direcciones");setClickable(true);}
        void reset(){x=z=0;pointer=-1;world.input(0,0);invalidate();}
        void set(float px,float py){
            float r=getWidth()*.32f;x=(px-getWidth()/2f)/r;z=(py-getHeight()/2f)/r;
            float n=(float)Math.hypot(x,z);if(n>1){x/=n;z/=n;}if(n<.12f){x=z=0;}
            world.input(x,z);invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:pointer=e.getPointerId(0);set(e.getX(),e.getY());return true;
                case MotionEvent.ACTION_MOVE:int i=e.findPointerIndex(pointer);if(i>=0)set(e.getX(i),e.getY(i));return true;
                case MotionEvent.ACTION_POINTER_UP:if(e.getPointerId(e.getActionIndex())==pointer)reset();return true;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:reset();performClick();return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){super.performClick();return true;}
        @Override protected void onDraw(Canvas c){
            float cx=getWidth()/2f,cy=getHeight()/2f,r=cx-dp(3);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff295350);c.drawCircle(cx,cy,r,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.3f));p.setColor(0xffe6f4db);c.drawCircle(cx,cy,r,p);
            p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<4;i++){c.save();c.rotate(i*90,cx,cy);c.drawLine(cx,cy-r*.78f,cx-r*.11f,cy-r*.65f,p);c.drawLine(cx,cy-r*.78f,cx+r*.11f,cy-r*.65f,p);c.restore();}
            p.setStyle(Paint.Style.FILL);p.setColor(0xfff1f0d7);c.drawCircle(cx+x*r*.48f,cy+z*r*.48f,r*.25f,p);
        }
    }
    private final class Stage extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);final Path path=new Path();
        final PetService.PetView squirrel;
        int petSize;
        Stage(Context c){super(c);squirrel=new PetService.PetView(c,pose,null);pose.manual=true;pose.x=.5f;pose.y=1;}
        float worldX(float x){float m=petSize*.35f;return m+(getWidth()-2*m)*x/PlaygroundPhysics.WIDTH;}
        float worldY(float z){return getHeight()*(.465f+.465f*z/PlaygroundPhysics.DEPTH);}
        float verticalScale(){return getHeight()*.092f;}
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
        void drawQuest(Canvas c,float u,float ground,float cam){
            Quest q=quest;int n=q.level;
            c.save();c.translate(-cam,ground);c.scale(u,u);
            for(float[] a:Quest.ledges[n]){
                float x=a[0],y=-a[1];
                oval(c,0xff714334,x,y+.14f,.76f,.19f);
                for(int j=-2;j<=2;j++)oval(c,0xffaf653c,x+j*.27f,y+.13f,.145f,.14f);
                p.setColor(0xff643831);c.drawRoundRect(x-.79f,y-.03f,x+.79f,y+.15f,.08f,.08f,p);
                p.setColor(0xffedb872);c.drawRoundRect(x-.76f,y,x+.76f,y+.085f,.04f,.04f,p);
                for(int j:new int[]{-1,1})oval(c,0xff68ba71,x+j*.61f,y-.035f,.15f,.065f);
            }
            for(int i=0;i<q.used.length;i++){
                float x=Quest.boxes[n][i];
                p.setColor(0xff613d38);c.drawRoundRect(x-.32f,-2.4f,x+.32f,-1.78f,.1f,.1f,p);
                p.setColor(q.used[i]?0xff987363:0xfff59939);c.drawRoundRect(x-.28f,-2.36f,x+.28f,-1.83f,.08f,.08f,p);
                if(!q.used[i]){
                    for(int j=0;j<6;j++)oval(c,0xfffff3ab,x+.13f*(float)Math.cos(j*1.047),-2.1f+.13f*(float)Math.sin(j*1.047),.077f,.077f);
                    oval(c,0xffa74730,x,-2.1f,.087f,.087f);
                }
            }
            for(int i=0;i<q.nuts.length;i++)if(!q.taken[i]){
                float x=q.nuts[i][0],y=-q.nuts[i][1]+.045f*(float)Math.sin(q.clock*4+i);
                oval(c,0xff874124,x,y,.177f,.215f);oval(c,0xffffbd30,x,y,.148f,.18f);
                oval(c,0xffffef92,x-.055f,y+.023f,.042f,.08f);
                oval(c,0xff884122,x,y-.115f,.192f,.093f);oval(c,0xffb76a2a,x,y-.15f,.15f,.043f);
                oval(c,0xff398055,x+.07f,y-.235f,.096f,.044f);
            }
            for(int i=0;i<q.dust.length;i++)if(q.dust[i]>0){
                float t=1-q.dust[i]/.46f;
                for(int j=0;j<12;j++){
                    int k=j/2;
                    float x=q.dustX[i]+(j%2==0?1:-1)*(.04f+t*(.88f+.31f*k));
                    float y=-.13f-t*(.34f+.19f*(k%3))-.13f*(float)Math.sin(t*3.14f);
                    float r=(.19f-.016f*k)*(1-t)*(1+2*t);
                    oval(c,0xffcb9464,x,y,r,r*.86f);
                    oval(c,k%2==0?0xffffedc5:0xfff9d79c,x,y-r*.18f,r*.94f,r*.79f);
                }
            }
            for(int i=0;i<q.dead.length;i++)if(!q.dead[i]){
                float x=q.bug(i),y=-.235f+.025f*(float)Math.sin(q.clock*12);
                for(int j=-1;j<=1;j++)oval(c,0xff372a4b,x+j*.255f,-.062f,.096f,.069f);
                oval(c,0xff302441,x,y,.396f,.28f);oval(c,0xff914592,x,y-.05f,.356f,.241f);
                oval(c,0xffd77ec2,x-.08f,y-.19f,.17f,.065f);
                for(int j:new int[]{-1,1}){
                    oval(c,0xff302441,x+j*.14f,y+.045f,.119f,.13f);
                    oval(c,0xffffe39e,x+j*.14f,y+.025f,.066f,.082f);
                    oval(c,0xff3d2642,x+j*.14f,y+.045f,.03f,.05f);
                }
            }
            for(float x:new float[]{q.route[1][1]+.25f,32.8f}){
                fill(c,0xff724537,x-.05f,-2.55f,x+.05f,0);
                oval(c,0xffffcf61,x,-2.56f,.11f,.11f);
                p.setColor(x>32?0xffeb5365:q.checkpoint>0?0xff46ba89:0xffffb343);
                path.reset();path.moveTo(x,-2.48f);path.lineTo(x+.9f,-2.17f);path.lineTo(x,-1.86f);path.close();c.drawPath(path,p);
                oval(c,0xfffff3c2,x+.23f,-2.17f,.097f,.097f);
            }
            if(q.flash>0)for(int j=0;j<8;j++){
                float r=(.4f-q.flash)*1.8f;
                oval(c,0xffffee88,q.fx+r*(float)Math.cos(j*.785f),-q.fy+r*(float)Math.sin(j*.785f),q.flash*.16f,q.flash*.16f);
            }
            c.restore();
        }
        void drawTrail(Canvas c,int w,int h){
            float unit=Math.min(w/7.6f,h/10.8f),ground=h*.74f;
            float cam=Math.max(0,Math.min(Trail.END*unit-w,trail.x*unit-w*.38f));
            int next=(int)(unit*1.94f);
            if(petSize!=next){petSize=next;squirrel.layout(0,0,next,next);}
            p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);
            p.setShader(new LinearGradient(0,0,0,ground,quest==null||quest.level==0?0xff76c7db:quest.level==1?0xffdf7983:0xff282557,quest==null||quest.level==0?0xffffefc1:quest.level==1?0xffffd68e:0xff978aca,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            p.setColor(0xffffedaa);c.drawCircle(w*.74f,h*.28f,unit*.8f,p);
            for(int j=0;j<12;j++)cloud(c,(j*5+1)*unit-cam*.15f,h*(.28f+.09f*(j%2)),unit*.75f);
            hill(c,0xff99c9b2,h*.54f,h*.20f,h*.04f);
            hill(c,0xff629e87,h*.62f,h*.12f,h*.025f);
            for(int j=0;j<35;j++){
                float xx=j*unit*1.4f-cam*.55f,yy=ground-unit*(.9f+.4f*(j%3));
                fill(c,0xff695544,xx-unit*.08f,yy,xx+unit*.08f,ground);
                p.setColor(0xff357864);c.drawCircle(xx,yy,unit*.72f,p);
                p.setColor(0xff529469);c.drawCircle(xx-unit*.13f,yy-unit*.21f,unit*.57f,p);
            }
            fill(c,0xff754b37,0,ground,w,h);
            fill(c,0xffa66b42,0,ground,w,ground+unit*.38f);
            for(int j=0;j<120;j++){
                float xx=j*unit*.32f-cam;
                p.setColor(0xff8e583b);c.drawCircle(xx,ground+unit*(.62f+(j*7%13)*.14f),unit*.07f,p);
                p.setColor(0xff65a539);c.drawCircle(xx,ground+unit*.05f,unit*.19f,p);
            }
            fill(c,0xffa6d953,0,ground-unit*.055f,w,ground+unit*.055f);
            for(float[] wall:trail.route){
                float l=wall[0]*unit-cam,r=wall[1]*unit-cam,t=ground-wall[2]*unit;
                if(r<0||l>w)continue;
                fill(c,0xff624b46,l,t,r,ground);
                int rows=Math.round(wall[2]/.45f);
                for(int j=0;j<rows;j++){
                    float y=t+(ground-t)*j/rows,dy=(ground-t)/rows;
                    float split=l+(r-l)*(j%2==0?.34f:.65f);
                    for(int k=0;k<2;k++){
                        float a=k==0?l:split,b=k==0?split:r;
                        p.setColor((j+k)%3==0?0xffbe8059:0xffd69a68);
                        c.drawRoundRect(a+1,y+1,b-1,y+dy-1,unit*.06f,unit*.06f,p);
                        fill(c,0xffedb77d,a+unit*.06f,y+2,b-unit*.06f,y+unit*.075f);
                    }
                }
                fill(c,0xff38644a,l-2,t,r+2,t+unit*.17f);
                fill(c,0xffaadd59,l-2,t-unit*.04f,r+2,t+unit*.065f);
            }
            if(quest!=null)drawQuest(c,unit,ground,cam);
            float gx=trail.x*unit-cam,gy=ground-trail.h*unit;
            float sy=ground-trail.floor(trail.x)*unit;
            p.setColor(0xff4a783d);c.drawOval(gx-unit*.4f,sy-unit*.04f,gx+unit*.4f,sy+unit*.04f,p);
            pose.heading=trail.heading;pose.phase=trail.phase;pose.gait=trail.gait;pose.animationClock=trail.clock;
            pose.landing=trail.landing;pose.climbPose=trail.state==PlaygroundPhysics.State.CLIMB?1:0;
            pose.activity=trail.state==PlaygroundPhysics.State.CHUTE?MotionController.Activity.PARACHUTE:MotionController.Activity.NONE;
            pose.scene=MotionController.Scene.PARACHUTE_DROP;pose.parachute=trail.canopy;
            squirrel.externalAirPose=trail.state==PlaygroundPhysics.State.JUMP||trail.state==PlaygroundPhysics.State.FREEFALL?.75f:0;
            c.save();c.translate(gx-next*.5f,gy-next+dp(1));squirrel.draw(c);c.restore();
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<10||h<10)return;
            if(trail!=null){drawTrail(c,w,h);return;}
            int next=Math.max(dp(90),(int)Math.min(w*.46f,h*.29f));
            if(next!=petSize){petSize=next;squirrel.layout(0,0,next,next);}
            p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,h*.53f,0xff9ad3dc,0xffffedc5,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            p.setColor(0xffffedb1);c.drawCircle(w*.82f,h*.16f,w*.085f,p);
            cloud(c,w*.23f,h*.20f,w*.10f);cloud(c,w*.72f,h*.26f,w*.085f);
            hill(c,0xff97c7ae,h*.40f,h*.12f,h*.015f);
            hill(c,0xff71a98d,h*.45f,h*.075f,h*.025f);
            // A broad, unobstructed, flat walking plane with a climbing wall.
            p.setShader(new LinearGradient(0,h*.465f,0,h,0xffd9e8a9,0xff92bd78,Shader.TileMode.CLAMP));
            c.drawRect(0,h*.465f,w,h,p);p.setShader(null);
            // A subtle terraced floor grid gives a clear depth direction.
            p.setColor(0xffafcf89);p.setStrokeWidth(dp(1));
            for(int z=0;z<=6;z++)c.drawLine(0,worldY(z),w,worldY(z),p);
            for(int x=1;x<10;x++)c.drawLine(worldX(x),worldY(0),worldX(x),worldY(6),p);
            p.setColor(0xffc7d994);c.drawOval(w*.05f,h*.72f,w*.95f,h*.91f,p);
            wall(c);
            float gx=worldX(world.x),gy=worldY(world.z),alt=verticalScale()*world.h;
            float shadow=petSize*(.18f-.055f*Math.min(1,world.h));
            p.setColor(0xff799c69);c.drawOval(gx-shadow,gy-dp(4),gx+shadow,gy+dp(7),p);
            pose.heading=world.heading;pose.phase=world.phase;pose.gait=world.gait;pose.animationClock=world.clock;
            pose.landing=world.landing;pose.climbPose=world.state==PlaygroundPhysics.State.CLIMB?1:0;
            pose.activity=world.state==PlaygroundPhysics.State.CHUTE||world.canopy>.001f?MotionController.Activity.PARACHUTE:MotionController.Activity.NONE;
            pose.scene=world.state==PlaygroundPhysics.State.CHUTE?MotionController.Scene.PARACHUTE_DROP:MotionController.Scene.PARACHUTE_LAND;
            pose.parachute=world.canopy;squirrel.externalAirPose=(world.state==PlaygroundPhysics.State.JUMP||world.state==PlaygroundPhysics.State.FREEFALL)?.74f:0;
            c.save();c.translate(gx-petSize/2f,gy-alt-petSize+dp(1));squirrel.draw(c);c.restore();
        }
    }
}

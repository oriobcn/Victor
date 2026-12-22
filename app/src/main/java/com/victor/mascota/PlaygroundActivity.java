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
    private final Park park=new Park();private PlaygroundPhysics world;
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
            text=park.guide();
            if(park.pulling)label="Subiendo";
            if(park.edge()>=1)label="Lanzarse";
            if(park.over||park.won)label="Repetir";
            if(!label.contentEquals(action.getText()))action.setText(label);
            action.setEnabled(!park.pulling&&(park.over||park.won||(world.state!=PlaygroundPhysics.State.JUMP&&world.state!=PlaygroundPhysics.State.CHUTE)));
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
        static final float DEPTH_SCALE=.34f;
        float unit(){return Math.min(getWidth()/6.65f,getHeight()/6.8f);}
        float worldX(float x){return getWidth()*.5f+(x-Math.max(3,Math.min(23,world.x)))*unit();}
        float worldY(float z){return getHeight()*.665f+(z-world.z)*unit()*DEPTH_SCALE;}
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
        void parkArt(Canvas c){
            Park a=park;
            float u=unit();
            c.save();c.translate(worldX(0),worldY(0));c.scale(u,u*DEPTH_SCALE);
            for(int j=0;j<3;j++){
                float xx=j==0?0:j==1?9:18;
                fill(c,j==0?0xff99cf76:j==1?0xffbbd777:0xff83c8a4,xx,0,j==0?9:j==1?18:26,14);
            }
            for(int i=0;i<180;i++){
                float xx=(i*173%257)*.1f,zz=(i*83%137)*.1f;
                oval(c,0xff76b16b,xx,zz,.11f,.039f);
                if(i%3==0){oval(c,i%2==0?0xffffedaa:0xffffb6ac,xx,zz-.07f,.06f,.09f);}
            }
            for(int i=0;i<100;i++){
                float xx=i*.26f,zz=7-2.6f*(float)Math.cos((xx-5)*.37);
                oval(c,0xffe6c88a,xx,zz,.81f,.82f);
            }
            for(int i=0;i<27;i++){
                float y=i%3*.15f;c.save();c.scale(1,1.9f);
                fill(c,0xff784933,i-.13f,y-1,i+.13f,y);
                oval(c,0xff266859,i,y-1,.72f,.96f);
                oval(c,i<10?0xff58a653:i<18?0xffec903d:0xff419685,i-.1f,y-1.24f,.62f,.78f);
                oval(c,0xffffda69,i+.23f,y-1.1f,.10f,.14f);c.restore();
            }
            for(int j=0;j<3;j++){
                c.save();
                if(j==0)c.translate(0,14);
                else {c.translate(j==1?0:26,0);c.rotate(90);}
                int length=j==0?26:14;
                fill(c,0xff784530,0,-.09f,length,.09f);
                for(int k=0;k<=length;k++){
                    fill(c,0xffab7240,k-.08f,-.21f,k+.08f,.18f);
                    fill(c,0xffffda8e,k-.09f,-.22f,k+.09f,-.11f);
                }
                c.restore();
            }
            for(int row=0;row<12;row++)for(int k=0;k<26;k++){
                float xx=k+.32f*(row%2),zz=15.35f+row*1.35f+.24f*(float)Math.sin(k*7.5+row);
                oval(c,0xff286456,xx,zz,.89f,1.4f);
                oval(c,0xff428465,xx,zz-.19f,.8f,1.16f);
                oval(c,0xff79ad62,xx-.2f,zz-.56f,.42f,.34f);
            }
            c.restore();wall(c);
            c.save();c.translate(worldX(0),worldY(0));c.scale(u,u);
            for(float[] g:a.gates){
                float x=g[0],y=g[1]*DEPTH_SCALE;
                oval(c,0xff503e80,x,y-.43f,.52f,.73f);
                oval(c,0xff75ffec,x,y-.43f,.44f,.65f);
                oval(c,0xff474693,x,y-.43f,.34f,.55f);
                for(int j=0;j<8;j++){double t=a.clock*2+j*.785;oval(c,0xffffefa8,x+.28f*(float)Math.cos(t),y-.43f+.41f*(float)Math.sin(t),.046f,.046f);}
            }
            for(float[] g:a.pads){
                float x=g[0],y=g[1]*DEPTH_SCALE;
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
            if(a.won)for(int j=-4;j<=4;j++)oval(c,0xffffdf54,cx+j*.13f,cy-1.5f+j*j*.04f,.14f,.14f);
            for(int i=0;i<3;i++)if((a.mask&(1<<i))==0){
                float[] g=a.goals[i];float x=g[0],y=g[1]*DEPTH_SCALE-g[2]*verticalScale()/u-.44f+.06f*(float)Math.sin(a.clock*3);
                fill(c,0xff985326,x-.08f,y,x+.08f,y+.43f);fill(c,0xffffd446,x-.05f,y,x+.05f,y+.4f);
                fill(c,0xffffd446,x,y+.27f,x+.19f,y+.39f);
                oval(c,0xffad6527,x,y,.24f,.24f);oval(c,0xffffe255,x,y,.2f,.2f);oval(c,0xff9b542b,x,y,.09f,.09f);
            }
            if(a.safe>0)oval(c,0xffffdf72,a.x,a.z*DEPTH_SCALE,.66f,.18f);
            c.restore();
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<10||h<10)return;

            int next=(int)(unit()*2.1f);
            if(next!=petSize){petSize=next;squirrel.layout(0,0,next,next);}
            p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,h*.53f,0xff9ad3dc,0xffffedc5,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            p.setColor(0xffffedb1);c.drawCircle(w*.82f,h*.16f,w*.085f,p);
            cloud(c,w*.23f,h*.20f,w*.10f);cloud(c,w*.72f,h*.26f,w*.085f);
            hill(c,0xff97c7ae,h*.40f,h*.12f,h*.015f);
            hill(c,0xff71a98d,h*.45f,h*.075f,h*.025f);
            fill(c,0xff548f65,0,Math.max(0,worldY(0)),w,h);
            parkArt(c);
            float gx=worldX(world.x),gy=worldY(world.z),alt=verticalScale()*world.h;
            float rim=park.edge();
            float plant=Math.min(1,rim*1.65f);if(world.state==PlaygroundPhysics.State.FREEFALL&&world.h>=Park.WALL_HEIGHT)plant=Math.max(0,1-world.airTime*6);
            float top=worldY(PlaygroundPhysics.WALL_FRONT)-verticalScale()*PlaygroundPhysics.WALL_HEIGHT;
            gy-=plant*(unit()*.1564f+dp(5));
            float shadow=petSize*(.18f-.055f*Math.min(1,world.h));
            float sy=rim>.65f?top-dp(4):worldY(world.z);
            p.setColor(rim>.65f?0xff97643b:0xff799c69);c.drawOval(gx-shadow,sy-dp(4),gx+shadow,sy+dp(7),p);
            pose.heading=world.state==PlaygroundPhysics.State.CLIMB?world.heading-rim*.36f:world.heading;
            squirrel.rim=rim;
            squirrel.fall=Math.min(1,Math.max(0,(1-world.vy)*.38f));
            squirrel.handLevel=(gy-alt-top)*3.6f/petSize;
            pose.phase=world.phase;pose.gait=world.gait;pose.animationClock=world.clock;
            pose.landing=world.landing;pose.climbPose=world.state==PlaygroundPhysics.State.CLIMB?1-Math.max(0,(rim-.65f)/.35f):0;
            pose.activity=world.state==PlaygroundPhysics.State.CHUTE||world.canopy>.001f?MotionController.Activity.PARACHUTE:MotionController.Activity.NONE;
            pose.scene=world.state==PlaygroundPhysics.State.CHUTE?MotionController.Scene.PARACHUTE_DROP:MotionController.Scene.PARACHUTE_LAND;
            pose.parachute=world.canopy;squirrel.externalAirPose=(world.state==PlaygroundPhysics.State.JUMP||world.state==PlaygroundPhysics.State.FREEFALL)?1:0;
            c.save();c.translate(gx-petSize/2f,gy-alt-petSize+dp(1));squirrel.draw(c);c.restore();
        }
    }
}

package com.victor.mascota;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/** Autonomous walking, chair and rocket scenes, plus independent manual controls. */
final class MotionController {
    static final float AUTO_SPEED_DP = 35f, MANUAL_SPEED_DP = 90f, JUMP_SECONDS = .70f;
    enum Scene { PAUSE, WALK, CHAIR_IN, SIT_DOWN, SITTING, STAND_UP, CHAIR_OUT,
                 ROCKET_IN, BOARD, FLY, LAND, DISEMBARK, ROCKET_OUT, MINI_IN, MINI_ACTIVE, MINI_OUT }
    enum Activity { NONE, CHAIR, ROCKET, SKATE, BUBBLES, DANCE, TELESCOPE, NAP, PRESENT }
    final Random random;
    float x=.5f, y=.55f, heading, phase, gait, lift;
    float chair, seated, rocket, riding, flame, mini, miniProgress;
    Activity activity=Activity.NONE;
    private Activity lastActivity=Activity.NONE;
    private final ArrayList<Activity> bag=new ArrayList<>(Arrays.asList(Activity.CHAIR,Activity.ROCKET,Activity.SKATE,Activity.BUBBLES,Activity.DANCE,Activity.TELESCOPE,Activity.NAP,Activity.PRESENT));
    private int bagIndex;
    boolean quiet;
    int rocketDirection=1;
    boolean manual;
    Scene scene=Scene.PAUSE;
    private float inputX,inputY,autoX,autoY,jumpTime,sceneTime,sceneLength=1.7f;
    private float flightStartX,flightStartY,flightEndX,flightEndY;
    private boolean jumping, activityDue;
    MotionController(Random random){this.random=random;}

    void setManual(boolean enabled){
        manual=enabled; inputX=inputY=0;
        jumping=false; jumpTime=lift=0;
        clearActivity();
        activityDue=false;
        enter(Scene.PAUSE,1.5f);
    }

    private void clearActivity(){
        chair=seated=rocket=riding=flame=mini=miniProgress=0;
        activity=Activity.NONE;
    }
    void setQuiet(boolean enabled){
        if(quiet==enabled)return;
        quiet=enabled;
        if(!manual&&enabled){clearActivity();activityDue=false;enter(Scene.PAUSE,1.5f);}
    }
    void surprise(){
        if(manual)return;
        startNextActivity();
    }
    private Activity nextActivity(){
        if(bagIndex>=bag.size()){
            Collections.shuffle(bag,random);
            if(bag.get(0)==lastActivity)Collections.swap(bag,0,1);
            bagIndex=0;
        }
        lastActivity=bag.get(bagIndex++);
        return lastActivity;
    }
    private void startNextActivity(){
        clearActivity();
        activity=nextActivity();
        if(activity==Activity.CHAIR)enter(Scene.CHAIR_IN,.65f);
        else if(activity==Activity.ROCKET)prepareRocket();
        else {
            if(activity==Activity.SKATE){
                rocketDirection=x>.5f?-1:1;
                flightStartX=x;flightStartY=y;
                flightEndX=rocketDirection==1?.88f:.12f;
                flightEndY=clamp(y+(y>.5f?-.09f:.09f),.1f,.9f);
            }
            enter(Scene.MINI_IN,.65f);
        }
    }

    void setInput(float vx,float vy){
        if(!manual)return;
        float length=(float)Math.hypot(vx,vy);
        if(length>1){vx/=length;vy/=length;}
        inputX=vx;inputY=vy;
    }

    boolean jump(){
        if(!manual||jumping)return false;
        jumping=true;jumpTime=0;return true;
    }

    private float clamp(float value,float low,float high){return Math.max(low,Math.min(high,value));}
    private float smooth(float u){u=clamp(u,0,1);return u*u*(3-2*u);}
    private float angleTowards(float current,float target,float maxStep){
        float difference=(float)Math.atan2(Math.sin(target-current),Math.cos(target-current));
        return current+clamp(difference,-maxStep,maxStep);
    }
    private void enter(Scene next,float length){scene=next;sceneTime=0;sceneLength=length;}
    private void pauseAfterWalk(){activityDue=!quiet;enter(Scene.PAUSE,1.4f+random.nextFloat()*1.1f);}
    private void pauseAfterActivity(){activityDue=false;clearActivity();enter(Scene.PAUSE,quiet?3.5f:.8f);}
    private void beginWalk(float width,float height){
        float targetX=.08f+.84f*random.nextFloat(),targetY=.08f+.84f*random.nextFloat();
        float vx=(targetX-x)*width,vy=(targetY-y)*height;
        float length=(float)Math.hypot(vx,vy);
        if(length<1f){pauseAfterWalk();return;}
        autoX=vx/length;autoY=vy/length;
        enter(Scene.WALK,3.8f+2.7f*random.nextFloat());
    }
    private void prepareRocket(){
        rocketDirection=x>.5f?-1:1;
        flightStartX=x;flightStartY=y;
        flightEndX=rocketDirection==1?.88f:.12f;
        flightEndY=y>.52f?.28f:.70f;
        enter(Scene.ROCKET_IN,.7f);
    }

    private void autoScene(float dt,float width,float height){
        sceneTime=Math.min(sceneLength,sceneTime+dt);
        float u=sceneLength>0?sceneTime/sceneLength:1;
        float ease=smooth(u);
        switch(scene){
            case PAUSE:
                if(u>=1){
                    if(!activityDue)beginWalk(width,height);
                    else startNextActivity();
                }
                break;
            case WALK: break;
            case CHAIR_IN:
                chair=ease;
                if(u>=1){chair=1;enter(Scene.SIT_DOWN,.65f);}
                break;
            case SIT_DOWN:
                seated=ease;
                if(u>=1){seated=1;enter(Scene.SITTING,3.3f);}
                break;
            case SITTING:
                if(u>=1)enter(Scene.STAND_UP,.65f);
                break;
            case STAND_UP:
                seated=1-ease;
                if(u>=1){seated=0;enter(Scene.CHAIR_OUT,.55f);}
                break;
            case CHAIR_OUT:
                chair=1-ease;
                if(u>=1){chair=0;pauseAfterActivity();}
                break;
            case ROCKET_IN:
                rocket=ease;
                if(u>=1){rocket=1;enter(Scene.BOARD,.8f);}
                break;
            case BOARD:
                riding=ease;
                if(u>=1){riding=1;enter(Scene.FLY,5.1f);}
                break;
            case FLY:
                x=flightStartX+(flightEndX-flightStartX)*ease;
                float arc=Math.min(.18f,Math.min(flightStartY,flightEndY)*.65f);
                y=clamp(flightStartY+(flightEndY-flightStartY)*ease-(float)Math.sin(Math.PI*u)*arc,0,1);
                flame=Math.min(1,u*7)*Math.min(1,(1-u)*7);
                if(u>=1){flame=0;enter(Scene.LAND,.65f);}
                break;
            case LAND:
                if(u>=1)enter(Scene.DISEMBARK,.65f);
                break;
            case DISEMBARK:
                riding=1-ease;
                if(u>=1){riding=0;enter(Scene.ROCKET_OUT,.55f);}
                break;
            case ROCKET_OUT:
                rocket=1-ease;
                if(u>=1){rocket=0;pauseAfterActivity();}
                break;
            case MINI_IN:
                mini=ease;
                if(activity==Activity.SKATE)riding=ease;
                if(activity==Activity.NAP)seated=ease*.9f;
                if(u>=1){mini=1;miniProgress=0;enter(Scene.MINI_ACTIVE,activity==Activity.NAP?6.5f:5.0f);}
                break;
            case MINI_ACTIVE:
                miniProgress=u;
                if(activity==Activity.SKATE){
                    x=flightStartX+(flightEndX-flightStartX)*ease;
                    y=clamp(flightStartY+(flightEndY-flightStartY)*ease+
                        (float)Math.sin(u*Math.PI*2)*.025f,0,1);
                }
                if(u>=1)enter(Scene.MINI_OUT,.7f);
                break;
            case MINI_OUT:
                mini=1-ease;
                if(activity==Activity.SKATE)riding=1-ease;
                if(activity==Activity.NAP)seated=(1-ease)*.9f;
                if(u>=1)pauseAfterActivity();
                break;
        }
    }

    void tick(float elapsed,float width,float height,float density){
        float dt=clamp(elapsed,0,.05f);
        width=Math.max(1,width);height=Math.max(1,height);
        if(!manual)autoScene(dt,width,height);
        float vx=manual?inputX:scene==Scene.WALK?autoX:0;
        float vy=manual?inputY:scene==Scene.WALK?autoY:0;
        float speed=(manual?MANUAL_SPEED_DP:AUTO_SPEED_DP)*density;
        float nextX=clamp(x+vx*speed*dt/width,0,1),nextY=clamp(y+vy*speed*dt/height,0,1);
        float actualX=(nextX-x)*width,actualY=(nextY-y)*height;
        x=nextX;y=nextY;
        boolean moving=Math.hypot(actualX,actualY)>.02;
        if(!manual&&scene==Scene.WALK&&(sceneTime>=sceneLength||!moving||
                (vx<0&&x<=0)||(vx>0&&x>=1)||(vy<0&&y<=0)||(vy>0&&y>=1)))pauseAfterWalk();
        float target=moving?(float)Math.atan2(actualX,actualY):0;
        if(activity==Activity.DANCE&&mini>0)target=(float)Math.sin(miniProgress*Math.PI*6)*.45f*mini;
        if(activity==Activity.TELESCOPE&&mini>0)target=.38f*mini;
        if(activity==Activity.BUBBLES&&mini>0)target=.18f*mini;
        heading=angleTowards(heading,target,dt*5.2f);
        float targetGait=moving?clamp((float)Math.hypot(vx,vy),0,1):0;
        gait+=(targetGait-gait)*Math.min(1,dt*11);
        phase=(phase+dt*(manual?9f:6.8f)*gait)%6.2831855f;
        if(gait<.01f)gait=0;
        if(jumping){
            jumpTime=Math.min(JUMP_SECONDS,jumpTime+dt);
            float progress=jumpTime/JUMP_SECONDS;
            lift=.70f*4f*progress*(1f-progress);
            if(progress>=1){lift=0;jumping=false;}
        }else lift=0;
    }
}

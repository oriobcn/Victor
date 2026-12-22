package com.victor.mascota;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/** Autonomous walking, chair and rocket scenes, plus independent manual controls. */
final class MotionController {
    static final float AUTO_SPEED_DP = 35f, MANUAL_SPEED_DP = 90f, JUMP_SECONDS = .70f;
    enum Scene { PAUSE, WALK, CHAIR_IN, SIT_DOWN, SITTING, STAND_UP, CHAIR_OUT,
                 ROCKET_IN, BOARD, FLY, LAND, DISEMBARK, ROCKET_OUT, MINI_IN, MINI_ACTIVE, MINI_OUT, DOOR_IN, DOOR_APPROACH, DOOR_ENTER, DOOR_TRANSFER, DOOR_REAPPEAR, DOOR_EXIT, DOOR_OUT, CLIMB_APPROACH, CLIMB_PREP, CLIMB_ASCEND, PARACHUTE_DROP, PARACHUTE_LAND }
    enum Activity { NONE, CHAIR, ROCKET, SKATE, BUBBLES, DANCE, TELESCOPE, NAP, PRESENT, ACORN, FISH, UMBRELLA, DRUM, PAINT, KITE, WAVE, BIKE, BALLOON, DOOR, RAIN, SCOOTER, PARACHUTE }
    final Random random;
    float x=0f, y=.55f, heading, phase, gait, lift, landing, animationClock, ridePhase, turnLean;
    private float travelYaw;
    float chair, seated, rocket, riding, flame, mini, miniProgress, parachute, climbPose, fallVelocity;
    private float climbSide,climbStartX,climbStartY;
    float doorX,doorY,doorAlpha,doorOpen,petVisible=1;
    private float doorStartX,doorStartY,doorExitX,doorExitY;
    Activity activity=Activity.NONE;
    private Activity lastActivity=Activity.NONE;
    private final ArrayList<Activity> bag=new ArrayList<>(Arrays.asList(Activity.CHAIR,Activity.ROCKET,Activity.SKATE,Activity.BUBBLES,Activity.DANCE,Activity.TELESCOPE,Activity.NAP,Activity.PRESENT,Activity.ACORN,Activity.FISH,Activity.UMBRELLA,Activity.DRUM,Activity.PAINT,Activity.KITE,Activity.WAVE,Activity.BIKE,Activity.BALLOON,Activity.DOOR,Activity.RAIN,Activity.SCOOTER,Activity.PARACHUTE));
    private PetBrain.Mood mood=PetBrain.Mood.CURIOSA;
    private Activity favorite=Activity.NONE;
    private int bagIndex;
    boolean quiet;
    int rocketDirection=1;
    boolean manual;
    Scene scene=Scene.PAUSE;
    private float inputX,inputY,autoX,autoY,jumpTime,sceneTime,sceneLength=1.7f;
    private float flightStartX,flightStartY,flightEndX,flightEndY;
    private boolean jumping, activityDue, returningToEdge;
    private float lastWidth=600,lastHeight=1000,lastDensity=2;
    private int doorSide;
    private static final float EDGE_EPS=.00001f;
    MotionController(Random random){this.random=random;}

    void setPersonality(PetBrain.Mood mood,Activity favorite){this.mood=mood;this.favorite=favorite;}
    void setManual(boolean enabled){
        manual=enabled; inputX=inputY=0;
        jumping=false; jumpTime=lift=landing=0;
        clearActivity();
        activityDue=false;
        enter(Scene.PAUSE,1.5f);
    }

    private void clearActivity(){
        chair=seated=rocket=riding=flame=mini=miniProgress=doorAlpha=doorOpen=0;
        petVisible=1;ridePhase=0;parachute=climbPose=fallVelocity=0;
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
            Activity first=mood==PetBrain.Mood.CANSADA?Activity.NAP:
                mood==PetBrain.Mood.TRANQUILA?Activity.TELESCOPE:
                mood==PetBrain.Mood.JUGUETONA?Activity.SKATE:favorite;
            if(first!=Activity.NONE&&first!=lastActivity)Collections.swap(bag,0,bag.indexOf(first));
            if(bag.get(0)==lastActivity)Collections.swap(bag,0,1);
            bagIndex=0;
        }
        lastActivity=bag.get(bagIndex++);
        return lastActivity;
    }
    private void startNextActivity(){requestActivity(nextActivity());}
    void requestActivity(Activity requested){
        if(manual||requested==Activity.NONE)return;
        clearActivity();
        activity=requested;
        if(activity==Activity.CHAIR)enter(Scene.CHAIR_IN,.65f);
        else if(activity==Activity.ROCKET)prepareRocket();
        else if(activity==Activity.PARACHUTE)prepareClimb();
        else if(activity==Activity.DOOR){
            doorStartX=x;doorStartY=y;
            doorSide=nearestSide(lastWidth,lastHeight);
            boolean atEdge=onEdge();
            if(doorSide==0||doorSide==2){
                doorY=doorSide==0?0:1;
                doorX=atEdge?clamp(x+(x<.5f?.32f:-.32f),.08f,.92f):x;
            }else{
                doorX=doorSide==1?1:0;
                doorY=atEdge?clamp(y+(y<.5f?.32f:-.32f),.08f,.92f):y;
            }
            enter(Scene.DOOR_IN,.65f);
        }else {
            if(isMiniRide()){
                if(activity==Activity.BALLOON)prepareAirRoute();
                else prepareGroundRoute();
            }
            enter(Scene.MINI_IN,.65f);
        }
    }

    boolean isMiniRide(){return activity==Activity.SKATE||activity==Activity.BIKE||activity==Activity.BALLOON||activity==Activity.SCOOTER;}
    void setInput(float vx,float vy){
        if(!manual)return;
        float length=(float)Math.hypot(vx,vy);
        if(length>1){vx/=length;vy/=length;}
        inputX=vx;inputY=vy;
    }

    void commandJump(){
        if(manual){jump();return;}
        clearActivity();activityDue=false;enter(Scene.PAUSE,1.3f);
        jumping=true;jumpTime=0;landing=0;
    }
    boolean jump(){
        if(!manual||jumping)return false;
        jumping=true;jumpTime=0;landing=0;return true;
    }

    private float clamp(float value,float low,float high){return Math.max(low,Math.min(high,value));}
    private float smooth(float u){u=clamp(u,0,1);return u*u*(3-2*u);}
    private float angleTowards(float current,float target,float maxStep){
        float difference=(float)Math.atan2(Math.sin(target-current),Math.cos(target-current));
        return current+clamp(difference,-maxStep,maxStep);
    }
    private void enter(Scene next,float length){scene=next;sceneTime=0;sceneLength=length;}
    boolean onEdge(){return x<=EDGE_EPS||x>=1-EDGE_EPS||y<=EDGE_EPS||y>=1-EDGE_EPS;}
    private int nearestSide(float width,float height){
        float[] d={y*height,(1-x)*width,(1-y)*height,x*width};
        int best=0;for(int i=1;i<4;i++)if(d[i]<d[best])best=i;return best;
    }
    // Clockwise: top rightward, right downward, bottom leftward, left upward.
    private int clockwiseSide(){
        if(y<=EDGE_EPS&&x<1-EDGE_EPS)return 0;
        if(x>=1-EDGE_EPS&&y<1-EDGE_EPS)return 1;
        if(y>=1-EDGE_EPS&&x>EDGE_EPS)return 2;
        return 3;
    }
    private void pauseAfterWalk(){
        activityDue=!quiet&&!returningToEdge;
        returningToEdge=false;
        enter(Scene.PAUSE,1.4f+random.nextFloat()*1.1f);
    }
    private void pauseAfterActivity(){activityDue=false;clearActivity();enter(Scene.PAUSE,quiet?3.5f:.8f);}
    private void beginWalk(float width,float height){
        returningToEdge=!onEdge();
        int side=returningToEdge?nearestSide(width,height):clockwiseSide();
        autoX=autoY=0;
        if(returningToEdge){
            switch(side){case 0:autoY=-1;break;case 1:autoX=1;break;case 2:autoY=1;break;default:autoX=-1;}
        }else{
            switch(side){case 0:y=0;autoX=1;break;case 1:x=1;autoY=1;break;case 2:y=1;autoX=-1;break;default:x=0;autoY=-1;}
        }
        float length=3.8f+2.7f*random.nextFloat();
        if(returningToEdge)length=Math.max(length,(autoX!=0?width:height)/(AUTO_SPEED_DP*lastDensity)+1);
        enter(Scene.WALK,length);
    }
    private void prepareGroundRoute(){
        flightStartX=x;flightStartY=y;
        flightEndX=x;flightEndY=y;
        int side=onEdge()?clockwiseSide():nearestSide(lastWidth,lastHeight);
        if(onEdge()){
            switch(side){case 0:flightEndX=1;flightEndY=0;break;case 1:flightEndX=1;flightEndY=1;break;case 2:flightEndX=0;flightEndY=1;break;default:flightEndX=0;flightEndY=0;}
        }else{
            switch(side){case 0:flightEndY=0;break;case 1:flightEndX=1;break;case 2:flightEndY=1;break;default:flightEndX=0;}
        }
        rocketDirection=flightEndX>=x?1:-1;
    }
    private void prepareAirRoute(){
        flightStartX=x;flightStartY=y;
        flightEndX=x;flightEndY=y;
        // Airborne adventures may cross the centre, but always land on a side.
        int side=nearestSide(lastWidth,lastHeight);
        switch(side){case 0:flightEndY=1;break;case 1:flightEndX=0;break;case 2:flightEndY=0;break;default:flightEndX=1;}
        rocketDirection=flightEndX>=x?1:-1;
    }
    private void prepareRocket(){
        prepareAirRoute();
        enter(Scene.ROCKET_IN,.7f);
    }

    private void prepareClimb(){
        climbSide=x<.5f?0:1;climbStartX=x;climbStartY=y;
        enter(Scene.CLIMB_APPROACH,Math.max(.45f,Math.abs(climbSide-x)*lastWidth/(AUTO_SPEED_DP*lastDensity)+.3f));
    }
    private void startAscend(){
        climbStartY=y;enter(Scene.CLIMB_ASCEND,Math.max(1.3f,Math.min(7f,y*lastHeight/(58*lastDensity)+.4f)));
    }
    private void startFall(){
        x=climbSide;y=0;fallVelocity=0;parachute=0;climbPose=0;
        enter(Scene.PARACHUTE_DROP,40f);
    }
    boolean isClimbing(){return climbPose>.01f;}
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
                if(u>=1){x=flightEndX;y=flightEndY;flame=0;enter(Scene.LAND,.65f);}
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
                if(isMiniRide())riding=ease;
                if(activity==Activity.NAP)seated=ease*.9f;
                if(u>=1){mini=1;miniProgress=0;enter(Scene.MINI_ACTIVE,activity==Activity.NAP?6.5f:activity==Activity.BALLOON?7.0f:5.5f);}
                break;
            case MINI_ACTIVE:
                miniProgress=u;
                if(isMiniRide()){
                    x=flightStartX+(flightEndX-flightStartX)*ease;
                    y=flightStartY+(flightEndY-flightStartY)*ease;
                    if(u>=1){x=flightEndX;y=flightEndY;}
                }
                if(u>=1)enter(Scene.MINI_OUT,.7f);
                break;
            case MINI_OUT:
                mini=1-ease;
                if(isMiniRide())riding=1-ease;
                if(activity==Activity.NAP)seated=(1-ease)*.9f;
                if(u>=1)pauseAfterActivity();
                break;
            case DOOR_IN:
                doorAlpha=ease;
                if(u>=1){doorAlpha=1;enter(Scene.DOOR_APPROACH,3.8f);}
                break;
            case DOOR_APPROACH:
                x=doorStartX+(doorX-doorStartX)*ease;
                y=doorStartY+(doorY-doorStartY)*ease;
                if(u>=1)enter(Scene.DOOR_ENTER,1.05f);
                break;
            case DOOR_ENTER:
                doorOpen=Math.min(1,u*2.2f);
                petVisible=1-smooth(Math.max(0,(u-.32f)/.68f));
                if(u>=1){petVisible=0;enter(Scene.DOOR_TRANSFER,.65f);}
                break;
            case DOOR_TRANSFER:
                doorAlpha=1-ease;
                if(u>=1){
                    doorAlpha=0;doorOpen=0;
                    if(doorSide==0||doorSide==2){
                        doorY=doorSide==0?1:0;doorX=doorX>.5f?.22f:.78f;
                        doorExitX=clamp(doorX+(doorX>.5f?-.16f:.16f),0,1);doorExitY=doorY;
                    }else{
                        doorX=doorSide==1?0:1;doorY=doorY>.5f?.22f:.78f;
                        doorExitX=doorX;doorExitY=clamp(doorY+(doorY>.5f?-.16f:.16f),0,1);
                    }
                    x=doorX;y=doorY;
                    enter(Scene.DOOR_REAPPEAR,.7f);
                }
                break;
            case DOOR_REAPPEAR:
                doorAlpha=ease;
                if(u>=1){doorAlpha=1;enter(Scene.DOOR_EXIT,1.4f);}
                break;
            case DOOR_EXIT:
                doorOpen=Math.min(1,u*3);
                float exit=smooth(Math.max(0,(u-.16f)/.84f));
                petVisible=exit;x=doorX+(doorExitX-doorX)*exit;y=doorY+(doorExitY-doorY)*exit;
                if(u>=1){petVisible=1;enter(Scene.DOOR_OUT,.8f);}
                break;
            case DOOR_OUT:
                doorOpen=1-ease;doorAlpha=1-ease;
                if(u>=1)pauseAfterActivity();
                break;
            case CLIMB_APPROACH:
                x=climbStartX+(climbSide-climbStartX)*ease;
                if(u>=1){
                    x=climbSide;
                    if(y<.3f){climbStartY=y;enter(Scene.CLIMB_PREP,3.8f);}
                    else startAscend();
                }
                break;
            case CLIMB_PREP:
                y=climbStartY+(.65f-climbStartY)*ease;
                climbPose+=(1-climbPose)*Math.min(1,dt*7);
                if(u>=1)startAscend();
                break;
            case CLIMB_ASCEND:
                y=climbStartY*(1-ease);
                climbPose+=(1-climbPose)*Math.min(1,dt*7);
                if(u>=1)startFall();
                break;
            case PARACHUTE_DROP:
                // Free fall followed by canopy inflation and quadratic-like
                // terminal-speed drag; collision at the bottom, no bounce.
                parachute=smooth((sceneTime-.24f)/.58f);
                float gravity=520f;
                float terminal=86f;
                fallVelocity=Math.max(0,fallVelocity+(gravity-parachute*gravity*fallVelocity*fallVelocity/(terminal*terminal))*dt);
                y=Math.min(1,y+fallVelocity*dt*lastDensity/height);
                if(y>=1){y=1;fallVelocity=0;landing=1;enter(Scene.PARACHUTE_LAND,.85f);}
                break;
            case PARACHUTE_LAND:
                parachute=1-ease;
                if(u>=1)pauseAfterActivity();
                break;
        }
    }

    static final float STEP_SPAN=.33f, STANCE=.60f, TAU=(float)(2*Math.PI);
    static float stepFraction(float phase){
        float p=(phase/TAU)%1f;return p<0?p+1:p;
    }
    // Local +Z points forward. Stance slides backwards relative to
    // the moving hip, while only swing carries the foot forward.
    static float stepForward(float phase){
        float u=stepFraction(phase);
        if(u<STANCE)return STEP_SPAN*(1-2*u/STANCE);
        float t=(u-STANCE)/(1-STANCE);float e=t*t*(3-2*t);
        return STEP_SPAN*(2*e-1);
    }
    static float stepLift(float phase){
        float u=stepFraction(phase);
        if(u<=STANCE)return 0;
        float t=(u-STANCE)/(1-STANCE);
        return .19f*(float)Math.pow(Math.sin(Math.PI*t),1.25);
    }
    void tick(float elapsed,float width,float height,float density){
        tick(elapsed,width,height,density,248*density/3.6f);
    }
    void tick(float elapsed,float width,float height,float density,float modelScale){
        float dt=clamp(elapsed,0,.05f);
        animationClock=(animationClock+dt)%300f;
        width=Math.max(1,width);height=Math.max(1,height);
        lastWidth=width;lastHeight=height;lastDensity=Math.max(.1f,density);
        float oldX=x,oldY=y;
        if(!manual)autoScene(dt,width,height);
        float rideX=(x-oldX)*width,rideY=(y-oldY)*height;
        float easeWalk=scene==Scene.WALK?Math.max(.09f,smooth(Math.min(sceneTime/.32f,(sceneLength-sceneTime)/.40f))):1;
        float vx=manual?inputX:scene==Scene.WALK?autoX*easeWalk:0;
        float vy=manual?inputY:scene==Scene.WALK?autoY*easeWalk:0;
        float speed=(manual?MANUAL_SPEED_DP:AUTO_SPEED_DP)*density;
        boolean wantsMove=Math.hypot(vx,vy)>.001;
        float wantedYaw=wantsMove?(float)Math.atan2(vx,vy):0;
        // Face the new direction before taking a step, especially when
        // the joystick reverses; never translate backward while turning.
        float predicted=wantsMove?angleTowards(heading,wantedYaw,dt*10.5f):heading;
        float alignment=wantsMove?(float)Math.cos(wantedYaw-predicted):0;
        float advance=wantsMove?smooth((alignment-.22f)/.78f):0;
        if(!manual&&scene==Scene.WALK&&autoY<0&&(x<=EDGE_EPS||x>=1-EDGE_EPS)&&!returningToEdge)advance=1;
        float nextX=clamp(x+vx*speed*advance*dt/width,0,1),nextY=clamp(y+vy*speed*advance*dt/height,0,1);
        float actualX=(nextX-x)*width,actualY=(nextY-y)*height;
        x=nextX;y=nextY;
        boolean moving=Math.hypot(actualX,actualY)>.02;
        if(!manual&&scene==Scene.WALK&&(sceneTime>=sceneLength||
                (vx<0&&x<=0)||(vx>0&&x>=1)||(vy<0&&y<=0)||(vy>0&&y>=1))){
            // An uphill wall climb ends with a parachute adventure, except in quiet mode.
            if(!quiet&&!returningToEdge&&vy<0&&y<=EDGE_EPS&&(x<=EDGE_EPS||x>=1-EDGE_EPS)){
                clearActivity();activity=Activity.PARACHUTE;climbSide=x<=EDGE_EPS?0:1;startFall();
            }else pauseAfterWalk();
        }
        float target=wantsMove?wantedYaw:0;
        // The entire vehicle and rider share this single, continuous yaw. It is
        // predicted through boarding, follows real velocity in motion, and holds
        // its last value through landing/dismounting instead of snapping.
        boolean travelling=(activity==Activity.ROCKET&&rocket>0)||
            (isMiniRide()&&mini>0);
        boolean doorWalking=scene==Scene.DOOR_APPROACH||scene==Scene.DOOR_EXIT||scene==Scene.CLIMB_APPROACH||scene==Scene.CLIMB_PREP||scene==Scene.CLIMB_ASCEND;
        boolean upWall=!manual&&scene==Scene.WALK&&autoY<0&&onEdge()&&(x<=EDGE_EPS||x>=1-EDGE_EPS)&&!returningToEdge;
        if(activity!=Activity.PARACHUTE)climbPose+=( (upWall?1:0)-climbPose)*Math.min(1,dt*8);
        if(travelling){
            if(scene==Scene.ROCKET_IN||scene==Scene.BOARD||scene==Scene.MINI_IN)
                travelYaw=(float)Math.atan2((flightEndX-flightStartX)*width,(flightEndY-flightStartY)*height);
            double distance=Math.hypot(rideX,rideY);
            if(distance>.012){
                travelYaw=(float)Math.atan2(rideX,rideY);
                ridePhase=(ridePhase+(float)distance/Math.max(1,density*14f))%125.6637f;
            }
            target=travelYaw;
        }
        if(doorWalking&&Math.hypot(rideX,rideY)>.012)target=(float)Math.atan2(rideX,rideY);
        if(upWall||scene==Scene.CLIMB_ASCEND||scene==Scene.CLIMB_PREP)
            target=(x<.5f?-1:1)*(float)Math.PI/2;
        if(scene==Scene.PARACHUTE_DROP||scene==Scene.PARACHUTE_LAND)target=0;
        if(activity==Activity.CHAIR&&chair>.02f)target=(float)Math.PI/2f;
        if(activity==Activity.DANCE&&mini>0)target=(float)Math.sin(miniProgress*Math.PI*6)*.45f*mini;
        if(activity==Activity.TELESCOPE&&mini>0)target=.38f*mini;
        if(activity==Activity.BUBBLES&&mini>0)target=.18f*mini;
        float previous=heading;
        heading=angleTowards(heading,target,dt*(travelling?4.8f:wantsMove?10.5f:6.4f));
        float delta=(float)Math.atan2(Math.sin(heading-previous),Math.cos(heading-previous));
        float desiredLean=dt>0?clamp(delta/dt*.024f,-.11f,.11f):0;
        turnLean+=(desiredLean-turnLean)*Math.min(1,dt*8f);
        float travelled=doorWalking?(float)Math.hypot(rideX,rideY):(float)Math.hypot(actualX,actualY);
        float targetGait=doorWalking?(travelled>.015f?.85f:0):moving?clamp((float)Math.hypot(vx,vy)*advance,0,1):0;
        gait+=(targetGait-gait)*Math.min(1,dt*11);
        // Advance the animation by distance instead of by wall clock. One
        // stance moves -2*STEP_SPAN, so match cadence to the drawn size.
        if(travelled>.001f&&(moving||doorWalking)){
            float projected=(float)Math.sqrt(Math.sin(heading)*Math.sin(heading)+.22f*.22f*Math.cos(heading)*Math.cos(heading));
            float cycleDistance=Math.max(1,modelScale*2*STEP_SPAN*Math.max(.60f,projected)/STANCE);
            phase=(phase+TAU*travelled/cycleDistance)%TAU;
        }
        if(gait<.01f)gait=0;
        if(jumping){
            jumpTime=Math.min(JUMP_SECONDS,jumpTime+dt);
            float progress=jumpTime/JUMP_SECONDS;
            lift=.70f*4f*progress*(1f-progress);
            if(progress>=1){lift=0;jumping=false;landing=1;}
        }else {lift=0;landing=Math.max(0,landing-dt/.19f);}
    }
}

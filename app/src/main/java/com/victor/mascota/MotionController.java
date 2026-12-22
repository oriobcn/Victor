package com.victor.mascota;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

/** Autonomous walking, chair and rocket scenes, plus independent manual controls. */
final class MotionController {
    static final float AUTO_SPEED_DP=35f,MANUAL_SPEED_DP=90f,JUMP_SECONDS=.70f;
    static final float JUMP_HEIGHT=.70f,JUMP_GRAVITY=8*JUMP_HEIGHT/(JUMP_SECONDS*JUMP_SECONDS),
        JUMP_LAUNCH=4*JUMP_HEIGHT/JUMP_SECONDS, FLOOR_GRAVITY_DP=620f;
    private static final float WALK_ACCEL_DP=240f,WALK_BRAKE_DP=620f,AIR_ACCEL_DP=170f;
    enum Scene { PAUSE, WALK, CHAIR_IN, SIT_DOWN, SITTING, STAND_UP, CHAIR_OUT,
                 ROCKET_IN, BOARD, FLY, LAND, DISEMBARK, ROCKET_OUT, MINI_IN, MINI_ACTIVE, MINI_OUT, DOOR_IN, DOOR_APPROACH, DOOR_ENTER, DOOR_TRANSFER, DOOR_REAPPEAR, DOOR_EXIT, DOOR_OUT, CLIMB_APPROACH, CLIMB_PREP, CLIMB_ASCEND, PARACHUTE_DROP, PARACHUTE_LAND }
    enum Activity { NONE, CHAIR, ROCKET, SKATE, BUBBLES, DANCE, TELESCOPE, NAP, PRESENT, ACORN, FISH, UMBRELLA, DRUM, PAINT, KITE, WAVE, BIKE, BALLOON, DOOR, RAIN, SCOOTER, PARACHUTE }
    final Random random;
    float x=0f, y=1f, heading, phase, gait, lift, landing, animationClock, ridePhase, turnLean;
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
    private float inputX,autoX,jumpVelocity,dropVelocity,sceneTime,sceneLength=1.7f;
    float horizontalVelocity;
    private int walkDirection=1;
    private Activity pendingActivity=Activity.NONE;
    private float flightStartX,flightStartY,flightEndX,flightEndY;
    private boolean jumping, activityDue;
    private float lastWidth=600,lastHeight=1000,lastDensity=2;
    private static final float EDGE_EPS=.00001f;
    MotionController(Random random){this.random=random;}

    void setPersonality(PetBrain.Mood mood,Activity favorite){this.mood=mood;this.favorite=favorite;}
    void setManual(boolean enabled){
        manual=enabled; inputX=0;horizontalVelocity=0;
        pendingActivity=Activity.NONE;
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
        if(!manual&&enabled){pendingActivity=Activity.NONE;clearActivity();horizontalVelocity=0;activityDue=false;enter(Scene.PAUSE,1.5f);}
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
        if(!onFloor()||jumping){
            // Interrupt an airborne adventure safely: gravity lands the pet
            // before a new chair, vehicle or door can be spawned.
            clearActivity();pendingActivity=requested;activityDue=false;
            horizontalVelocity=0;enter(Scene.PAUSE,1.3f);return;
        }
        pendingActivity=Activity.NONE;
        horizontalVelocity=0;clearActivity();y=1;
        activity=requested;
        if(activity==Activity.CHAIR)enter(Scene.CHAIR_IN,.65f);
        else if(activity==Activity.ROCKET)prepareRocket();
        else if(activity==Activity.PARACHUTE)prepareClimb();
        else if(activity==Activity.DOOR){
            doorStartX=x;doorStartY=1;
            doorY=1;doorX=clamp(x+(x<.5f?.32f:-.32f),.08f,.92f);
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
        // A platformer joystick: vertical stick travel never lifts the pet.
        inputX=clamp(vx,-1,1);
    }
    boolean onFloor(){return y>=1-EDGE_EPS;}
    boolean grounded(){return onFloor()&&!jumping&&lift<=EDGE_EPS;}
    void commandJump(){
        if(manual){jump();return;}
        if(!grounded())return;
        pendingActivity=Activity.NONE;clearActivity();horizontalVelocity=0;activityDue=false;
        enter(Scene.PAUSE,1.3f);startJump();
    }
    private void startJump(){jumping=true;jumpVelocity=JUMP_LAUNCH;lift=0;landing=0;}
    boolean jump(){
        if(!manual||!grounded())return false;
        startJump();return true;
    }

    private float clamp(float value,float low,float high){return Math.max(low,Math.min(high,value));}
    private float smooth(float u){u=clamp(u,0,1);return u*u*(3-2*u);}
    private float angleTowards(float current,float target,float maxStep){
        float difference=(float)Math.atan2(Math.sin(target-current),Math.cos(target-current));
        return current+clamp(difference,-maxStep,maxStep);
    }
    private void enter(Scene next,float length){scene=next;sceneTime=0;sceneLength=length;}
    boolean onEdge(){return x<=EDGE_EPS||x>=1-EDGE_EPS||y<=EDGE_EPS||y>=1-EDGE_EPS;}
    private void pauseAfterWalk(){
        horizontalVelocity=0;activityDue=!quiet;
        enter(Scene.PAUSE,1.4f+random.nextFloat()*1.1f);
    }
    private void pauseAfterActivity(){
        activityDue=false;horizontalVelocity=0;clearActivity();
        enter(Scene.PAUSE,quiet?3.5f:.8f);
    }
    private void beginWalk(float width,float height){
        if(x<=EDGE_EPS)walkDirection=1;
        else if(x>=1-EDGE_EPS)walkDirection=-1;
        autoX=walkDirection;
        enter(Scene.WALK,3.8f+2.7f*random.nextFloat());
    }
    private void prepareGroundRoute(){
        flightStartX=x;flightStartY=1;
        flightEndX=x<.5f?1:0;flightEndY=1;
        rocketDirection=flightEndX>=x?1:-1;
    }
    private void prepareAirRoute(){
        // All aircraft take off from and return to the same horizontal floor.
        flightStartX=x;flightStartY=1;
        flightEndX=x<.5f?.90f:.10f;flightEndY=1;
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
                float arc=.57f;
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
                    y=activity==Activity.BALLOON?1-.48f*(float)Math.sin(Math.PI*ease):1;
                    if(u>=1){x=flightEndX;y=1;}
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
                    doorY=1;doorX=doorX>.5f?.22f:.78f;
                    doorExitX=clamp(doorX+(doorX>.5f?-.16f:.16f),0,1);doorExitY=1;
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
        boolean dropping=activity==Activity.NONE&&!onFloor();
        if(dropping){
            dropVelocity+=FLOOR_GRAVITY_DP*dt;
            y=Math.min(1,y+dropVelocity*dt*density/height);
            if(onFloor()){y=1;dropVelocity=0;landing=1;}
        }else dropVelocity=0;
        if(!manual&&!dropping&&!jumping){
            if(pendingActivity!=Activity.NONE){Activity requested=pendingActivity;pendingActivity=Activity.NONE;requestActivity(requested);}
            else autoScene(dt,width,height);
        }
        float rideX=(x-oldX)*width,rideY=(y-oldY)*height;
        boolean locomotion=manual||scene==Scene.WALK;
        float easeWalk=scene==Scene.WALK?Math.max(.09f,smooth(Math.min(sceneTime/.32f,(sceneLength-sceneTime)/.40f))):1;
        float input=manual?inputX:scene==Scene.WALK&&onFloor()?autoX*easeWalk:0;
        boolean wantsMove=Math.abs(input)>.001f;
        float speed=manual?MANUAL_SPEED_DP:AUTO_SPEED_DP;
        // Brake first on reversal, then rotate and accelerate in the new
        // direction. A floor/wall contact kills the blocked velocity.
        boolean braking=wantsMove&&horizontalVelocity*input<-.01f;
        float turnIntent=braking?Math.signum(horizontalVelocity):wantsMove?Math.signum(input):
            Math.abs(horizontalVelocity)>1?Math.signum(horizontalVelocity):0;
        float target=turnIntent*(float)Math.PI/2;
        float predicted=angleTowards(heading,target,dt*10.5f);
        float alignment=turnIntent!=0?(float)Math.cos(target-predicted):0;
        float advance=wantsMove&&!braking?smooth((alignment-.22f)/.78f):0;
        float oldVelocity=horizontalVelocity;
        if(locomotion){
            float goal=input*speed*advance;
            float accel=grounded()?(Math.abs(goal)<Math.abs(horizontalVelocity)||braking?WALK_BRAKE_DP:WALK_ACCEL_DP):AIR_ACCEL_DP;
            if(!wantsMove&&grounded())accel=WALK_BRAKE_DP;
            horizontalVelocity+=clamp(goal-horizontalVelocity,-accel*dt,accel*dt);
            if(braking&&Math.signum(horizontalVelocity)!=Math.signum(oldVelocity))horizontalVelocity=0;
            float nx=x+(oldVelocity+horizontalVelocity)*.5f*dt*density/width;
            x=clamp(nx,0,1);
            if(nx<=0||nx>=1){horizontalVelocity=0;}
        }else horizontalVelocity=0;
        float actualX=(x-oldX)*width;
        boolean moving=locomotion&&Math.abs(actualX)>.02f;
        if(!manual&&scene==Scene.WALK&&(sceneTime>=sceneLength||
                (autoX<0&&x<=0)||(autoX>0&&x>=1))){
            if(x<=EDGE_EPS)walkDirection=1;
            else if(x>=1-EDGE_EPS)walkDirection=-1;
            pauseAfterWalk();
        }
        // The entire vehicle and rider share this single, continuous yaw. It is
        // predicted through boarding, follows real velocity in motion, and holds
        // its last value through landing/dismounting instead of snapping.
        boolean travelling=(activity==Activity.ROCKET&&rocket>0)||
            (isMiniRide()&&mini>0);
        boolean doorWalking=scene==Scene.DOOR_APPROACH||scene==Scene.DOOR_EXIT||scene==Scene.CLIMB_APPROACH||scene==Scene.CLIMB_PREP||scene==Scene.CLIMB_ASCEND;
        if(activity!=Activity.PARACHUTE)climbPose+=(0-climbPose)*Math.min(1,dt*8);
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
        if(scene==Scene.CLIMB_ASCEND||scene==Scene.CLIMB_PREP)
            target=(x<.5f?-1:1)*(float)Math.PI/2;
        if(scene==Scene.PARACHUTE_DROP||scene==Scene.PARACHUTE_LAND)target=(climbSide<.5f?1:-1)*1.5707963f;
        if(activity==Activity.CHAIR&&chair>.02f)target=(float)Math.PI/2f;
        if(activity==Activity.DANCE&&mini>0)target=(float)Math.sin(miniProgress*Math.PI*6)*.45f*mini;
        if(activity==Activity.TELESCOPE&&mini>0)target=.38f*mini;
        if(activity==Activity.BUBBLES&&mini>0)target=.18f*mini;
        float previous=heading;
        heading=angleTowards(heading,target,dt*(travelling?4.8f:turnIntent!=0?10.5f:6.4f));
        float delta=(float)Math.atan2(Math.sin(heading-previous),Math.cos(heading-previous));
        float desiredLean=dt>0?clamp(delta/dt*.024f,-.11f,.11f):0;
        turnLean+=(desiredLean-turnLean)*Math.min(1,dt*8f);
        float travelled=doorWalking?(float)Math.hypot(rideX,rideY):Math.abs(actualX);
        float targetGait=doorWalking?(travelled>.015f?.85f:0):moving&&grounded()?clamp(Math.abs(horizontalVelocity)/speed,0,1):0;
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
            lift+=jumpVelocity*dt-.5f*JUMP_GRAVITY*dt*dt;
            jumpVelocity-=JUMP_GRAVITY*dt;
            if(lift<=0&&jumpVelocity<0){lift=0;jumpVelocity=0;jumping=false;landing=1;}
            else lift=clamp(lift,0,JUMP_HEIGHT+.001f);
        }else {lift=0;landing=Math.max(0,landing-dt/.19f);}
    }
}

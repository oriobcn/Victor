package com.victor.mascota;

/** World coordinates: x (left/right), z (depth), h (height in metres-like units).
 *  The desktop patrol uses a separate floor; this playground has a true 2D floor. */
final class PlaygroundPhysics {
    static final float WIDTH=10, DEPTH=6, RADIUS=.46f;
    static final float WALL_LEFT=2.15f,WALL_RIGHT=7.85f,WALL_FRONT=.85f,WALL_HEIGHT=2.35f;
    static final float GRAVITY=9.8f, JUMP_SPEED=3.45f;
    enum State{GROUND,JUMP,CLIMB,FREEFALL,CHUTE}
    State state=State.GROUND;
    float x=5,z=4.4f,h,vx,vz,vy,heading,phase,gait,landing,canopy,clock;
    float inputX,inputZ,airTime; 
    private static float clamp(float v,float a,float b){return Math.max(a,Math.min(b,v));}
    private static float approach(float a,float b,float step){return a+clamp(b-a,-step,step);}
    private static float smooth(float t){t=clamp(t,0,1);return t*t*(3-2*t);}
    private static float turn(float a,float b,float dt){return a+clamp((float)Math.atan2(Math.sin(b-a),Math.cos(b-a)),-dt*9,dt*9);}
    void input(float x,float z){float n=(float)Math.hypot(x,z);inputX=n>1?x/n:x;inputZ=n>1?z/n:z;}
    boolean nearWall(){return x>=WALL_LEFT-RADIUS*.25f&&x<=WALL_RIGHT+RADIUS*.25f&&z<=WALL_FRONT+RADIUS+.12f;}
    boolean action(){
        if(state==State.CLIMB){
            state=State.FREEFALL;vy=JUMP_SPEED;vz=1.6f;airTime=canopy=0;return true;
        }
        if(state==State.FREEFALL){state=State.CHUTE;airTime=0;return true;}
        if(state==State.GROUND&&nearWall()){beginClimb();return true;}
        if(state==State.GROUND){state=State.JUMP;vy=JUMP_SPEED;h=.001f;airTime=0;landing=0;return true;}
        return false;
    }
    private void beginClimb(){state=State.CLIMB;z=WALL_FRONT+RADIUS;h=0;vx=vz=vy=0;landing=0;}
    void tick(float elapsed){
        float dt=clamp(elapsed,0,.05f);clock=(clock+dt)%300;
        landing=Math.max(0,landing-dt*4.8f);
        if(state==State.CLIMB){
            heading=turn(heading,(float)Math.PI,dt);float prev=h;
            float oldX=x;
            h=clamp(h-inputZ*1.35f*dt,0,WALL_HEIGHT);
            x=clamp(x+inputX*1.45f*dt,WALL_LEFT-.12f,WALL_RIGHT+.12f);
            float travel=(float)Math.hypot(x-oldX,h-prev);
            phase=(phase+travel*10)%6.2831855f;gait=travel>.00001f?1:0;
            if(h==0&&inputZ>.12f){state=State.GROUND;gait=0;}
            return;
        }
        float ox=x,oz=z;boolean airborne=state!=State.GROUND;

        float speed=state==State.CHUTE?1.5f:2.55f,accel=airborne?6:14;
        float tx=inputX*speed,tz=inputZ*speed;

        if(Math.abs(inputX)<.01f)vx=approach(vx,0,dt*(airborne?4:18));else vx=approach(vx,tx,accel*dt);
        if(Math.abs(tz)<.01f)vz=approach(vz,0,dt*(airborne?4:18));else vz=approach(vz,tz,accel*dt);
        float nx=clamp(x+vx*dt,RADIUS,WIDTH-RADIUS),nz=clamp(z+vz*dt,RADIUS,DEPTH-RADIUS);
        if(nx==RADIUS||nx==WIDTH-RADIUS)vx=0;
        if(nz==RADIUS||nz==DEPTH-RADIUS)vz=0;
        boolean overlaps=nx>WALL_LEFT-RADIUS&&nx<WALL_RIGHT+RADIUS&&nz<WALL_FRONT+RADIUS;
        if(overlaps){
            if(z>=WALL_FRONT+RADIUS-.001f){nz=WALL_FRONT+RADIUS;vz=0;}
            else if(x<WALL_LEFT){nx=WALL_LEFT-RADIUS;vx=0;}
            else if(x>WALL_RIGHT){nx=WALL_RIGHT+RADIUS;vx=0;}
            else {nz=WALL_FRONT+RADIUS;vz=0;}
        }
        x=nx;z=nz;
        if(airborne){
            airTime+=dt;
            if(state==State.CHUTE){
                canopy=smooth(airTime/.22f);
                float rate=canopy*GRAVITY/1.30f;
                vy=rate<.001f?vy-GRAVITY*dt:(vy+GRAVITY/rate)*(float)Math.exp(-rate*dt)-GRAVITY/rate;
                h+=vy*dt;
            }else {h+=vy*dt-.5f*GRAVITY*dt*dt;vy-=GRAVITY*dt;}
            if(h<=0&&vy<0){h=0;vy=0;state=State.GROUND;landing=1;airTime=0;}
        }else {h=0;vy=0;}
        if(state!=State.CHUTE)canopy=approach(canopy,0,dt*2.7f);
        float move=(float)Math.hypot(x-ox,z-oz);
        float targetGait=state==State.GROUND?clamp(move/Math.max(.0001f,dt*2.55f),0,1):0;
        gait=approach(gait,targetGait,dt*8);
        if(move>.0001f){
            phase=(phase+move*7.8f)%6.2831855f;
            if(state!=State.CHUTE&&state!=State.FREEFALL)heading=turn(heading,(float)Math.atan2((x-ox),(z-oz)),dt);
            else heading=turn(heading,0,dt);
        }else if(state==State.CHUTE||state==State.FREEFALL)heading=turn(heading,0,dt);
    }
}

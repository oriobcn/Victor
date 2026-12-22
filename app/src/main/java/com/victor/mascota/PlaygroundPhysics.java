package com.victor.mascota;

/** World coordinates: x (left/right), z (depth), h (height in metres-like units).
 *  The desktop patrol uses a separate floor; this playground has a true 2D floor. */
class PlaygroundPhysics {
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

final class Trail extends PlaygroundPhysics {
    static final float END=34, HALF=.33f;
    static final float[][] walls={{5,6.6f,2.25f},{11,13,3.35f},{17,18.6f,2.65f},{22,24,3.7f},{28,30,3}};
    int grip=-1,face=1;
    Trail(){x=1.6f;heading=1.5708f;}
    float floor(float px){
        for(float[] w:walls)if(px>w[0]-HALF&&px<w[1]+HALF)return w[2];
        return 0;
    }
    boolean summit(){return grip>=0&&h>=walls[grip][2];}
    @Override boolean action(){
        if(state==State.GROUND){
            state=h>0?State.FREEFALL:State.JUMP;vy=5.5f;airTime=canopy=landing=0;return true;
        }
        if(state==State.CLIMB){
            int dir=summit()&&inputX*face>=-.1f?face:-face;
            vx=dir*4.6f;vy=5.5f;grip=-1;state=State.FREEFALL;airTime=canopy=0;return true;
        }
        if(state==State.FREEFALL){state=State.CHUTE;airTime=0;return true;}
        return false;
    }
    @Override void tick(float elapsed){
        float dt=Math.min(.05f,Math.max(0,elapsed));clock+=dt;landing=Math.max(0,landing-dt*5);
        if(state==State.CLIMB){
            float old=h;
            if(Math.abs(inputZ)>.18f)h=Math.max(0,Math.min(walls[grip][2],h-inputZ*dt*2.15f));
            gait=old==h?0:1;phase+=Math.abs(h-old)*7;
            if(h==0&&inputZ>0){state=State.GROUND;grip=-1;gait=0;}
            return;
        }
        float old=x;
        boolean ground=state==State.GROUND;
        float goal=inputX*(state==State.CHUTE?3.3f:4.6f);
        float step=dt*(ground?32:state==State.CHUTE?10:Math.abs(inputX)<.1f?2:11);
        vx+=Math.max(-step,Math.min(step,goal-vx));
        float nx=Math.max(.85f,Math.min(END-.85f,x+vx*dt));
        if(!ground){
            airTime+=dt;
            if(state==State.CHUTE){
                canopy=Math.min(1,airTime*5);
                float rate=canopy*8;
                vy=(vy-13*dt)/(1+rate*dt);
                h+=vy*dt;
            }else{h+=vy*dt-6.5f*dt*dt;vy-=13*dt;}
        }
        for(int i=0;i<walls.length;i++){
            float[] w=walls[i];float l=w[0]-HALF,r=w[1]+HALF;
            if(h>=w[2]||nx<=l||nx>=r)continue;
            if(x>l&&x<r)continue;
            face=x<=l?1:-1;nx=face==1?l:r;vx=0;
            if(state==State.JUMP&&h>0){
                grip=i;x=nx;state=State.CLIMB;vy=gait=0;heading=face*1.5708f;return;
            }
        }
        x=nx;
        float base=floor(x);
        if(ground&&h>base){state=State.FREEFALL;vy=airTime=0;}
        if(h<=base&&vy<=0){
            if(!ground)landing=1;
            h=base;vy=canopy=0;state=State.GROUND;
        }
        float dist=Math.abs(x-old);
        gait=state==State.GROUND&&dist>.0001f?1:0;phase+=dist*5;
        if(state==State.CHUTE)heading=0;
        else if(dist>.0001f)heading=x>old?1.5708f:-1.5708f;
    }
}

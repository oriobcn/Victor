package com.victor.mascota;

/** World coordinates: x (left/right), z (depth), h (height in metres-like units).
 *  The desktop patrol uses a separate floor; this playground has a true 2D floor. */
class PlaygroundPhysics {
    static final float WIDTH=48, DEPTH=14, RADIUS=.46f;
    static final float WALL_LEFT=2.15f,WALL_RIGHT=7.85f,WALL_FRONT=.85f,WALL_HEIGHT=2.35f;
    static final float GRAVITY=9.8f, JUMP_SPEED=3.45f;
    enum State{GROUND,JUMP,CLIMB,FREEFALL,CHUTE}
    State state=State.GROUND;
    float x=5,z=4.4f,h,vx,vz,vy,heading,phase,gait,landing,canopy,clock;
    float inputX,inputZ,airTime; 
    private static float clamp(float v,float a,float b){return Math.max(a,Math.min(b,v));}
    private static float approach(float a,float b,float step){return a+clamp(b-a,-step,step);}
    private static float smooth(float t){t=clamp(t,0,1);return t*t*(3-2*t);}
    static float turn(float a,float b,float dt){return a+clamp((float)Math.atan2(Math.sin(b-a),Math.cos(b-a)),-dt*9,dt*9);}
    void input(float x,float z){float n=(float)Math.hypot(x,z);inputX=n>1?x/n:x;inputZ=n>1?z/n:z;}
    float pace(){return 2.55f;}
    boolean hasWall(){return true;}
    boolean nearWall(){return hasWall()&&x>=WALL_LEFT-RADIUS*.25f&&x<=WALL_RIGHT+RADIUS*.25f&&z<=WALL_FRONT+RADIUS+.12f;}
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

        float speed=state==State.CHUTE?1.5f:pace(),accel=airborne?6:14;
        float tx=inputX*speed,tz=inputZ*speed;

        if(Math.abs(inputX)<.01f)vx=approach(vx,0,dt*(airborne?4:18));else vx=approach(vx,tx,accel*dt);
        if(Math.abs(tz)<.01f)vz=approach(vz,0,dt*(airborne?4:18));else vz=approach(vz,tz,accel*dt);
        float nx=clamp(x+vx*dt,RADIUS,WIDTH-RADIUS),nz=clamp(z+vz*dt,RADIUS,DEPTH-RADIUS);
        if(nx==RADIUS||nx==WIDTH-RADIUS)vx=0;
        if(nz==RADIUS||nz==DEPTH-RADIUS)vz=0;
        boolean overlaps=hasWall()&&nx>WALL_LEFT-RADIUS&&nx<WALL_RIGHT+RADIUS&&nz<WALL_FRONT+RADIUS;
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
            heading=turn(heading,(float)Math.atan2(x-ox,z-oz),dt);
        }
    }
}

class Trail extends PlaygroundPhysics {
    static final float END=34, HALF=.33f;
    static final float[][] walls={{5,6.6f,2.25f},{11,13,3.35f},{17,18.6f,2.65f},{22,24,3.7f},{28,30,3}};
    float[][] route=walls;
    int grip=-1,face=1;
    Trail(){x=1.6f;heading=1.5708f;}
    float floor(float px){
        for(float[] w:route)if(px>w[0]-HALF&&px<w[1]+HALF)return w[2];
        return 0;
    }
    boolean summit(){return grip>=0&&h>=route[grip][2];}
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
            if(Math.abs(inputZ)>.18f)h=Math.max(0,Math.min(route[grip][2],h-inputZ*dt*2.15f));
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
        for(int i=0;i<route.length;i++){
            float[] w=route[i];float l=w[0]-HALF,r=w[1]+HALF;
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
        if(dist>.0001f){
            float target=x>old?1.5708f:-1.5708f;
            heading=state==State.CHUTE||state==State.FREEFALL?turn(heading,target,dt*1.9f):target;
        }
    }
}

final class Quest extends Trail {
    static final String[] names={"Avellanar","Cumbres de miel","Bosque lunar"};
    static final float[][][] routes={
        {{6,7.5f,1.8f},{15,17,2.4f},{25,26.7f,3.2f}},
        {{4.8f,6,2.9f},{10,11.4f,2},{19,21,3.5f},{28,29.3f,2.6f}},
        {{7,8.4f,3.6f},{13,14.4f,2.4f},{17,18.3f,3.3f},{23,24.5f,2.8f},{28,29.6f,3.9f}}
    };
    static final float[][][] ledges={
        {{3.8f,.85f},{9.5f,1.45f},{12,.85f},{19,2},{21.3f,1.1f},{29,1.7f}},
        {{2.8f,.85f},{8,2.4f},{13.6f,1.4f},{16,.8f},{23,2.7f},{25,1.8f},{30.8f,1}},
        {{3.8f,.85f},{5.4f,1.7f},{10.5f,2.9f},{15.7f,2.8f},{20,2.4f},{21.5f,1.5f},{26.4f,2.8f},{31,2.7f}}
    };
    static final float[][] patrols={{10,21,29.6f},{8,15.8f,24,31},{4,10.6f,20.7f,26.3f,31.4f}};
    static final float[][] boxes={{2.8f,11,20,30},{3,14,24.8f},{2.8f,11,20,26}};
    int level,score,hearts,checkpoint,bank;
    boolean finished,failed,cleared;
    float immunity,flash,fx,fy;
    boolean[] taken,dead,used;
    float[][] nuts;
    Quest(){load(0);}
    void load(int n){
        level=n;route=routes[n];hearts=3;checkpoint=0;cleared=failed=finished=false;
        taken=new boolean[ledges[n].length+route.length+3];nuts=new float[taken.length][2];
        int i=0;
        for(float[] a:ledges[n])nuts[i++]=new float[]{a[0],a[1]+.55f};
        for(float[] a:route)nuts[i++]=new float[]{(a[0]+a[1])/2,a[2]+.55f};
        for(float a:new float[]{2.1f,3.3f,32})nuts[i++]=new float[]{a,.55f};
        dead=new boolean[patrols[n].length];dust=new float[dead.length];dustX=new float[dead.length];used=new boolean[boxes[n].length];respawn();immunity=0;
    }
    void respawn(){
        x=checkpoint==0?1.1f:route[checkpoint-1][1]-.5f;h=super.floor(x);
        vx=vy=canopy=gait=landing=airTime=flash=0;grip=-1;heading=1.5708f;
        state=State.GROUND;immunity=1.8f;input(0,0);
    }
    float[] dust,dustX;
    float bug(int i){return patrols[level][i]+.79f*(float)Math.sin(clock*(1.4f+level*.24f)+i);}
    float support(float px,float limit){
        float base=super.floor(px);
        for(float[] a:ledges[level])if(Math.abs(px-a[0])<.84f&&limit>=a[1]-.001f)base=Math.max(base,a[1]);
        for(float bx:boxes[level])if(Math.abs(px-bx)<.51f&&limit>=2.39f)base=Math.max(base,2.4f);
        return base;
    }
    @Override float floor(float px){return support(px,h);}
    @Override boolean action(){
        if(finished){score=bank=0;load(0);return true;}
        if(failed){score=bank;load(level);return true;}
        if(cleared){bank=score;load(level+1);return true;}
        return super.action();
    }
    void reward(float a,float b,int v){score+=v;flash=.4f;fx=a;fy=b;}
    @Override void tick(float elapsed){
        if(finished||failed||cleared)return;
        float dt=Math.min(.05f,elapsed);immunity=Math.max(0,immunity-dt);flash=Math.max(0,flash-dt);
        for(int k=0;k<dust.length;k++)dust[k]=Math.max(0,dust[k]-dt);
        float prev=h;super.tick(dt);
        if(state==State.CLIMB)return;
        if(vy<=0){
            float top=support(x,prev);
            if(prev>=top&&h<=top){h=top;vy=canopy=0;state=State.GROUND;}
        }
        for(int i=0;i<used.length;i++){
            float bx=boxes[level][i];
            if(Math.abs(x-bx)<.47f&&vy>0&&prev<=.76f&&h>=.76f){
                h=.76f;vy=0;
                if(!used[i]){used[i]=true;reward(bx,2.62f,5);hearts=Math.min(3,hearts+1);}
            }
        }
        for(int i=0;i<nuts.length;i++){
            float[] a=nuts[i];
            if(!taken[i]&&Math.abs(x-a[0])<.49f&&Math.abs(h+.55f-a[1])<.65f){taken[i]=true;reward(a[0],a[1],1);}
        }
        if(x>route[1][1])checkpoint=2;
        for(int i=0;i<dead.length;i++){
            if(dead[i]||Math.abs(x-bug(i))>.58f||h>.53f)continue;
            if(prev>=.39f&&vy<0){
                dust[i]=.46f;dustX[i]=bug(i);dead[i]=true;state=State.JUMP;vy=4.8f;h=.55f;canopy=0;reward(x,h,3);
            }else if(immunity<=0){
                if(--hearts==0){failed=true;state=State.GROUND;}else respawn();
                return;
            }
        }
        if(x>=32.7f&&state==State.GROUND){finished=level==2;cleared=!finished;}
    }
}

class Park extends PlaygroundPhysics {
    final float[][] goals={{5,1.31f,2.25f},{13,10,1.28f},{23,4,0},{22,11,0}};
    float[][] pads={{13,10},{9,5},{20,8}};
    final float[][] gates={{2,11},{24,7}};
    final float[][] bugs={{7,5},{11,8},{17,10},{21,4},{22,9},{16,5}};
    final float[][] nuts={{4,4},{6,4},{5,3},{8,5},{9,6},{10,7},{11,9},{12,10},{14,10},{16,9},{18,8},{20,7},{21,6},{22,5},{23,6},{23,8},{22,10},{3,8},{2,10},{18,3}};
    int keys,coins,hp=3,mask,kills;
    boolean won,over,locked;
    float safe,dust,dx,dz;
    float distance(float[] a){return (float)Math.hypot(x-a[0],z-a[1]);}
    float bx(int i){return bugs[i][0]+1.25f*(float)Math.sin(clock*1.6+i);}
    int target(){
        int t=3;float d=100;
        for(int i=0;i<3;i++)if((mask&(1<<i))==0&&distance(goals[i])<d){t=i;d=distance(goals[i]);}
        return t;
    }
    String guide(){
        if(over)return "Sin vidas · "+coins+" bellotas";
        if(won)return "¡Tesoro!  "+coins+"/20 bellotas";
        int i=target();float[] a=goals[i];
        if(distance(a)<1.6f&&i<2)return i==0?"Trepa por el centro del muro":"Pisa la seta roja";
        int dir=(int)Math.round(Math.atan2(a[1]-z,a[0]-x)*4/Math.PI);
        return "♥♥♥".substring(0,hp)+"   "+keys+"/3 llaves   "+coins+"/20   "+"→↘↓↙←↖↑↗".charAt((dir+8)%8)+(i==3?" Cofre":"");
    }
    @Override boolean action(){
        if(pulling)return false;
        if(over||won){
            x=5;z=4.4f;state=State.GROUND;h=vx=vz=vy=canopy=safe=dust=0;
            keys=coins=mask=kills=collected=0;hp=3;locked=won=over=false;return true;
        }
        return super.action();
    }
    static final float GRAB=1.36f;
    boolean pulling;
    float edge(){return state==State.CLIMB?Math.max(0,Math.min(1,(h-GRAB)/(WALL_HEIGHT-GRAB))):0;}
    int collected;
    @Override void tick(float elapsed){
        if(won||over)return;
        float old=h;
        float stickX=inputX,stickZ=inputZ;
        if(pulling){
            inputX=0;inputZ=edge()<.35f?-.95f:edge()<.65f?-.63f:-.86f;
        }
        super.tick(elapsed);
        inputX=stickX;inputZ=stickZ;
        if(state==State.CLIMB){
            if(old<GRAB&&h>=GRAB)pulling=true;
            if(h>=WALL_HEIGHT)pulling=false;
            if(edge()>0)heading=3.14159f-Math.min(1,edge()*3)*1.14f;
        }
        safe=Math.max(0,safe-elapsed);dust=Math.max(0,dust-elapsed);
        if(state==State.GROUND){
            for(float[] pad:pads)if(distance(pad)<.54f){state=State.FREEFALL;vy=5.9f;h=.01f;airTime=0;break;}
            if(distance(gates[0])>.9f&&distance(gates[1])>.9f)locked=false;
            for(int i=0;i<2&&!locked;i++)if(distance(gates[i])<.56f){
                x=gates[1-i][0];z=gates[1-i][1];locked=true;safe=1;
            }
        }
        for(int i=0;i<3;i++)if((mask&(1<<i))==0&&distance(goals[i])<.68f&&Math.abs(h-goals[i][2])<.38f){mask|=1<<i;keys++;}
        for(int i=0;i<nuts.length;i++)if((collected&(1<<i))==0&&distance(nuts[i])<.53f&&h<.8f){collected|=1<<i;coins++;if(coins%5==0)hp=Math.min(3,hp+1);}
        if(!(this instanceof Forest))for(int i=0;i<bugs.length;i++)if((kills&(1<<i))==0&&Math.hypot(x-bx(i),z-bugs[i][1])<.57f&&h<.41f){
            if(old>.21f&&vy<0){
                kills|=1<<i;dx=bx(i);dz=bugs[i][1];dust=.42f;vy=3.9f;state=State.JUMP;canopy=0;
            }else if(safe<=0){safe=2;if(--hp==0){over=true;return;}}
        }
        won=keys==3&&distance(goals[3])<.72f&&state==State.GROUND;
    }
}

final class Forest extends Park {
    final float[][] limbs={{31,2,2.7f}};
    @Override boolean hasWall(){return false;}
    Forest(){
        goals[0]=new float[]{8,3,0};goals[1]=new float[]{14,11,0};goals[2]=new float[]{20,4,0};
        pads=new float[0][];
        gates[0]=new float[]{2,12};gates[1]=new float[]{24,2};
        for(int i=0;i<nuts.length;i++){
            nuts[i][0]=new float[]{5,6,7,9,10,11,12,13,15,16,17,18,19,21,22,23,24,32,35,41}[i];
            nuts[i][1]=new float[]{7,6,4,4,6,8,9,10,10,8,6,5,4,5,7,9,10,8,6,5}[i];
        }
    }
    final float[][] foes={{29,5},{34,10},{38,4},{41,8},{45,7}};
    float spin,shot,sx,sz,sh,ux,uz,cool,flash,shield,notice,slide,impact,drag,roll,lag,wind,stun;
    int branch=-1,enemyMask,boss=5,spent,pack,event,armor=2,ammo=8;
    boolean tree,doubled,opened,crest,inside,cave,mission,found;
    String line="";
    void cue(String m){notice=2.2f;line=m;event=2;}
    float grace,buffer,refill,blink,beat,treeGrip;
    static final float PIXEL=1.76f/192f;
    static final float GRAB=2.7f-170*PIXEL/.92f;
    static final int[] CONTACT={22,25,66,133,181,182,189,192};
    static final int[] HAND_X={132,138,164,147,148,151,145,129};
    static int gripFrame(float h){return ((int)(h*.92f/(3.2f*PIXEL)))%16;}
    static float mantleHeight(float q){
        float[] time=GRIP_TIMES;
        for(int i=1;i<time.length;i++)if(q<time[i]){
            float k=(q-time[i-1])/(time[i]-time[i-1]);
            float pixel=CONTACT[i-1]+k*(CONTACT[i]-CONTACT[i-1]);
            return 2.7f-(192-pixel)*PIXEL/.92f;
        }
        return 2.7f;
    }
    static final float[] GRIP_TIMES={0,.14f,.25f,.38f,.465f,.72f,.83f,.96f};
    static int mantleFrame(float q){return q<.1f?0:q<.19f?1:q<.31f?2:q<.45f?3:q<.62f?4:q<.76f?5:q<.9f?6:7;}
    static float gripOffset(float q){return (132-HAND_X[mantleFrame(q)])*PIXEL;}
    boolean shortTap;
    int checkpoint(){return crest?3:opened?2:keys>0?1:0;}
    void recover(){
        int n=checkpoint();
        x=n==3?42:n==2?29:n==1?13:5;z=n==3?7:n==2?7:n==1?8:4.4f;
        hp=3;over=locked=tree=inside=cave=doubled=pulling=false;
        state=State.GROUND;branch=-1;input(0,0);
        h=vx=vz=vy=landing=canopy=airTime=spin=slide=shot=roll=dust=grace=buffer=treeGrip=0;
        ammo=Math.max(5,ammo);safe=2.5f;cue("Punto de control · 3 vidas");
    }
    void press(){
        shortTap=false;
        if(!action()&&state==State.JUMP&&vy<0&&h<.52f)buffer=.13f;
    }
    float pace(){return tumble>0?5.7f:duck>.3f?1.12f:slide>0?5.3f:Math.hypot(inputX,inputZ)>.85?4.25f:2.55f;}
    float range(float a,float b){return (float)Math.hypot(a-x,b-z);}
    float plank(int i){return limbs[i][0]+(i==2?.48f*(float)Math.sin(clock*1.6f):0);}
    float altitude(int i){return limbs[i][2]+(i==2?.18f*(float)Math.sin(clock*2):0);}
    boolean trunk(){return range(31,2)<.94f&&h<.6f;}
    boolean extra(){return (pack&1)!=0&&!doubled&&state==State.JUMP;}
    void release(){shortTap=true;if(state==State.JUMP&&vy>1.8f)vy=1.8f;}
    int money(){return coins+Integer.bitCount(kills)+Integer.bitCount(enemyMask)*2+(mission?5:0)+(found?5:0)-spent;}
    void buy(int item){
        if((pack&item)!=0)return;
        int cost=item==1?4:2;
        if(money()<cost){cue("Te faltan bellotas");return;}
        spent+=cost;pack|=item;cue(item==1?"Doble salto desbloqueado":"Pañuelo equipado");
    }
    static final int COUNT=11;
    final int[] health={4,4,4,4,4,4,4,4,5,4,5};
    final float[] pushX=new float[COUNT],pushZ=new float[COUNT],lift=new float[COUNT],up=new float[COUNT],recoil=new float[COUNT];
    final float[] kickX=new float[COUNT],kickZ=new float[COUNT];
    float shotVy,blade,chain,freeze,sparks,hitX,hitZ,hitH,duck,tumble,dodgeCooldown,runPhase,foot=1.57f,walkAngle=1.57f;
    boolean low,queued;
    int struck,combo;
    int maxLife(int i){return i==8||i==10?5:4;}
    int life(int i){return i==10?boss:health[i];}
    float mobX(int i){return (i<6?bx(i):foes[i-6][0])+pushX[i];}
    float mobZ(int i){return (i<6?bugs[i][1]:foes[i-6][1])+pushZ[i];}
    float mobY(int i){return (i<6?0:foeH(i-6))+lift[i];}
    boolean gone(int i){return i<6?(kills&(1<<i))!=0:(enemyMask&(1<<(i-6)))!=0||i==10&&!crest||i==7&&buried();}
    void crouch(boolean on){
        low=on;
        if(on&&state==State.GROUND&&!inside&&!over&&!won&&spin==0&&dodgeCooldown==0&&Math.hypot(inputX,inputZ)>.3f){
            tumble=.42f;dodgeCooldown=.76f;safe=Math.max(safe,.34f);event=3;
        }
    }
    void attack(){
        if(over||won||tree||state==State.CLIMB||inside||tumble>0)return;
        if(spin>0){if(spin<.18f)queued=true;return;}
        blade=Math.hypot(inputX,inputZ)>.2f?(float)Math.atan2(inputX,inputZ):heading;
        combo=chain>0?(combo+1)%3:0;chain=.82f;spin=.42f;struck=0;event=3;
    }
    boolean active(){return spin<=.30f&&spin>.145f;}
    void contacts(float old,float t){
        for(int i=0;i<COUNT;i++){
            recoil[i]=Math.max(0,recoil[i]-t);
            float decay=(float)Math.exp(-t*7);
            float back=(float)Math.exp(-t*(recoil[i]>0?.6f:4));
            pushX[i]=pushX[i]*back+kickX[i]*(1-decay)/7;
            pushZ[i]=pushZ[i]*back+kickZ[i]*(1-decay)/7;
            kickX[i]*=decay;kickZ[i]*=decay;
            up[i]-=GRAVITY*t;lift[i]+=up[i]*t;
            if(lift[i]<0){lift[i]=0;up[i]=0;}
            if(gone(i)||recoil[i]>0)continue;
            float ax=mobX(i),az=mobZ(i),ay=mobY(i),ex=ax-x,ez=az-z;
            float dist=(float)Math.hypot(ex,ez);
            float reach=i==10?.83f:.56f;
            boolean body=dist<reach&&Math.abs(h-ay)<(duck>.6f?.27f:.49f);
            boolean stomp=body&&vy<0&&old>ay+.26f;
            float front=ex*(float)Math.sin(blade)+ez*(float)Math.cos(blade);
            float side=ex*(float)Math.cos(blade)-ez*(float)Math.sin(blade);
            boolean slash=active()&&(struck&(1<<i))==0&&front>-.16f&&front<(combo==2?1.58f:1.35f)&&Math.abs(side)<.73f&&Math.abs(h-ay)<.91f;
            boolean bolt=shot>0&&Math.hypot(sx-ax,sz-az)<reach&&Math.abs(sh-ay-.32f)<.55f;
            if(slash||stomp||bolt){
                if(slash)struck|=1<<i;
                if(bolt)shot=0;
                if(stomp){vy=4.4f;state=State.JUMP;branch=-1;canopy=0;}
                sparks=.19f;hitX=ax;hitZ=az;hitH=ay+.38f;
                boolean heavy=slash&&combo==2;
                freeze=heavy?.085f:slash?.06f:.035f;event=4;
                float kick=i==10?1.65f:heavy?6.6f:4.1f;
                kickX[i]=kick*(dist>.01f?ex/dist:(float)Math.sin(blade));
                kickZ[i]=kick*(dist>.01f?ez/dist:(float)Math.cos(blade));
                up[i]=i==10?1.15f:heavy?3.2f:2.45f;recoil[i]=.26f;
                if(i==10){beat=.2f;boss--;health[i]=boss;}else health[i]--;
                if(life(i)<=0){
                    puff(ax,az);
                    if(i<6)kills|=1<<i;else enemyMask|=1<<(i-6);
                    if(i==10)won=true;
                }
            }else if(body&&tumble<=0){
                if(safe<=0&&shield<=0){
                    hurt();
                    freeze=.065f;spin=0;queued=false;
                    vx=-ex*4/Math.max(.1f,dist);vz=-ez*4/Math.max(.1f,dist);
                    if(state==State.GROUND){state=State.JUMP;vy=2.2f;airTime=0;branch=-1;}
                }
                if(over)return;
            }
        }
    }
    void fire(){
        if(over||won||inside||shot>0||ammo<=0)return;
        ammo--;shot=.85f;sx=x;sz=z;sh=h+.36f;
        float angle=Math.hypot(inputX,inputZ)>.2f?(float)Math.atan2(inputX,inputZ):heading;
        ux=(float)Math.sin(angle);uz=(float)Math.cos(angle);
        float target=sh,best=6,tx=ux,tz=uz;
        for(int i=-bugs.length;i<foes.length;i++){
            int b=-i-1;
            if(i<0?(kills&(1<<b))!=0:(enemyMask&(1<<i))!=0||i==4&&!crest||i==1&&buried())continue;
            float ax=(i<0?bx(b):foes[i][0])-x,az=(i<0?bugs[b][1]:foes[i][1])-z;
            float d=(float)Math.hypot(ax,az),alt=i<0?0:foeH(i);
            if(d>.01f&&d<best&&Math.abs(alt-h)<.88f&&ax*ux+az*uz>.86f*d){
                best=d;tx=ax/d;tz=az/d;target=alt+.32f;
            }
        }
        float flight=Math.max(.06f,best/9);
        shotVy=(target-sh)/flight+.5f*GRAVITY*flight;
        ux=tx;uz=tz;event=3;
    }
    boolean action(){
        if(over){tumble=0;queued=low=false;recover();return true;}
        if(tumble>0)return false;
        if(won){
            for(int i=0;i<COUNT;i++){health[i]=maxLife(i);kickX[i]=kickZ[i]=pushX[i]=pushZ[i]=up[i]=lift[i]=recoil[i]=0;}queued=low=false;
            super.action();grace=buffer=stun=cool=refill=treeGrip=0;foes[0][0]=29;foes[0][1]=5;enemyMask=spent=pack=0;armor=2;boss=5;ammo=8;
            rescued=crest=opened=tree=inside=cave=found=mission=doubled=false;branch=-1;
            shot=spin=slide=shield=notice=roll=0;return true;
        }
        if(inside){inside=false;cave=false;return true;}
        if(treeGrip>0)return false;
        if(tree){tree=false;state=State.FREEFALL;vy=3;airTime=0;return true;}
        if(state==State.GROUND){
            if(trunk()&&!opened){cue("Abre el cofre con las tres llaves");return false;}
            if(trunk()){tree=true;state=State.CLIMB;vx=vz=0;x=31;z=2;return true;}
            if(range(39,9)<1&&h<.1f&&!opened){cue("Abre el cofre antes de entrar");return false;}
            if((range(39,9)<1||range(36,2)<1)&&h<.1f){
                inside=true;cave=range(36,2)<1;
                if(cave&&!found){found=true;shield=18;cue("Gruta secreta · escudo y 5 bellotas");}
                if(!cave){crest=true;cue("Sello del bosque · busca al guardián");}
                return true;
            }
            if(range(3,7)<1){inside=true;cave=false;return true;}
            if(branch>=0){branch=-1;state=State.JUMP;event=1;vy=4.25f;airTime=0;return true;}
        }
        if(grace>0&&state==State.FREEFALL){grace=0;state=State.JUMP;vy=4.25f;airTime=0;event=1;return true;}
        if(state==State.JUMP&&h>1&&vy<0&&!extra()){state=State.CHUTE;airTime=0;return true;}
        if(extra()){doubled=true;vy=4.4f;roll=.48f;event=1;return true;}
        boolean ok=super.action();if(ok&&state==State.JUMP){vy=4.35f;event=1;}return ok;
    }
    String label(String s){
        if(over)return "Continuar";if(won)return "Repetir";
        if(inside)return "Salir";
        if(tree)return treeGrip>0?"Subiendo":"Lanzarse";
        if(grace>0)return "Saltar";
        if(extra())return "Doble";
        if(state==State.JUMP&&h>1&&vy<0)return "Abrir";
        if(state==State.GROUND){
            if(trunk())return "Trepar";
            if(range(3,7)<1||range(36,2)<1||range(39,9)<1)return "Entrar";
        }
        return s;
    }
    String point(float a,float b){return "→↘↓↙←↖↑↗".charAt(((int)Math.round(Math.atan2(b-z,a-x)*4/Math.PI)+8)%8)+" ";}
    String guide(){
        if(over)return "Retoma desde el último control";
        if(won)return "¡Valle salvado! · "+coins+"/20";
        if(notice>0)return line;
        if(inside)return cave?"Gruta de cristal":"Tienda · "+money()+" bellotas";
        if(tree)return "Sube con el joystick ↑";
        if(range(3,7)<1)return "Entra en la tienda del búho";
        if(state==State.CHUTE)return wind<0?"← Viento hacia la izquierda":"Viento hacia la derecha →";
        if(range(36,2)<1)return "Entrada oculta";
        if(!opened&&x<6&&coins==0&&clock<7)return "Desliza abajo a la izquierda · Búho ↙";
        if(!opened){
            int i=target();float[] g=goals[i];
            return "♥♥♥".substring(0,hp)+"   "+keys+"/3   "+coins+"/20   "+point(g[0],g[1])+(i==3?"Cofre":"Llave");
        }
        String status="♥♥♥".substring(0,hp)+"  ";
        if(!crest)return status+(x<28?point(27,7)+"Puente":range(39,9)<1?"Entra al santuario":point(39,9)+"Santuario");
        return status+point(45,7)+"Guardián  "+boss+"/5";
    }
    float foeH(int i){return i==0?.62f+.17f*(float)Math.sin(clock*6):i==3?1.7f*(1+(float)Math.sin(clock*2))*.5f:0;}
    void hurt(){if(safe<=0&&shield<=0){safe=1.7f;blink=.4f;event=4;if(--hp<=0)over=true;}}
    void puff(float a,float b){dx=a;dz=b;dust=.42f;event=3;}
    @Override void tick(float elapsed){
        float t=Math.min(.05f,elapsed);
        if(over||won)return;
        notice=Math.max(0,notice-t);
        if(inside)return;
        if(freeze>0){freeze=Math.max(0,freeze-t);return;}
        sparks=Math.max(0,sparks-t);tumble=Math.max(0,tumble-t);dodgeCooldown=Math.max(0,dodgeCooldown-t);
        chain=Math.max(0,chain-t);
        duck=Math.max(0,Math.min(1,duck+(low&&state==State.GROUND&&tumble==0&&spin==0?1:-1)*t*9));
        if(spin==0&&queued){queued=false;attack();}
        grace=Math.max(0,grace-t);buffer=Math.max(0,buffer-t);
        blink=Math.max(0,blink-t);beat=Math.max(0,beat-t);
        if(ammo<3){refill+=t;if(refill>=2){ammo++;refill=0;}}else refill=0;
        float old=h,oldV=vy,oldX=x,oldZ=z,oldSpeed=(float)Math.hypot(vx,vz);
        int before=coins,prior=keys,life=hp;
        spin=Math.max(0,spin-t);slide=Math.max(0,slide-t);roll=Math.max(0,roll-t);
        stun=Math.max(0,stun-t);shield=Math.max(0,shield-t);cool=Math.max(0,cool-t);
        flash=Math.max(0,flash-t);impact=Math.max(0,impact-t*3);
        wind=.85f*(float)Math.sin(clock*.85);
        if(shot>0){shot-=t;sx+=ux*t*9;sz+=uz*t*9;
            sh+=shotVy*t-.5f*GRAVITY*t*t;shotVy-=GRAVITY*t;
            if(sh<=0){sh=shot=0;puff(sx,sz);}
        }
        if(shield>0)safe=Math.max(.2f,safe);
        if(tree){
            clock=(clock+t)%300;
            if(h>=GRAB||treeGrip>0)treeGrip=Math.min(1,treeGrip+t/.94f);
            float climbed=Math.max(0,Math.min(GRAB,h-inputZ*t*1.14f));
            h=treeGrip>0?mantleHeight(treeGrip):climbed;
            heading=3.14f-Math.min(1,treeGrip*3)*1.14f;phase+=Math.abs(old-h)*10;
            if(treeGrip>=1||h==0&&inputZ>0){tree=false;treeGrip=0;state=State.GROUND;branch=h>0?0:-1;}
            return;
        }
        
        super.tick(t);
        if(won){won=false;if(!opened){opened=true;shield=16;cue("Escudo · cruza el puente →");}}
        if(over)return;
        if(state==State.CHUTE&&old>0&&h>0&&airTime<.04f)event=3;
        if(state==State.JUMP&&nearWall()&&inputZ<-.3f&&h>.16f){state=State.CLIMB;vx=vz=vy=0;z=1.31f;}
        if(opened&&state==State.JUMP&&trunk()&&inputZ<-.35f){tree=true;state=State.CLIMB;x=31;z=2;vx=vz=vy=0;}
        if(branch>=0){
            h=altitude(branch);
            if(Math.abs(x-plank(branch))>.87f||Math.abs(z-2)>.82f){branch=-1;state=State.FREEFALL;airTime=0;grace=.115f;}
        }else if(x>29&&vy<=0&&state!=State.CLIMB){
            for(int i=limbs.length-1;i>=0;i--){
                float y=altitude(i);
                if(Math.abs(x-plank(i))<.87f&&Math.abs(z-2)<.82f&&old>=y-.03f&&h<=y){
                    branch=i;h=y;state=State.GROUND;vy=canopy=0;landing=1;break;
                }
            }
        }
        if(state==State.CHUTE&&z>WALL_FRONT+RADIUS)x=Math.max(RADIUS,Math.min(WIDTH-RADIUS,x+wind*t));
        if(state==State.GROUND&&buffer>0&&!nearWall()&&!trunk()){
            buffer=0;state=State.JUMP;vy=shortTap?1.8f:4.35f;event=1;airTime=0;doubled=false;branch=-1;
        }
        if(state==State.GROUND){grace=0;doubled=false;if(oldV< -2){impact=Math.min(1,-oldV/6);event=1;}}
        if(oldSpeed>3&&Math.hypot(inputX,inputZ)<.1)slide=.14f;
        drag+=(vx-drag)*Math.min(1,t*5);
        if(coins>before||keys>prior){flash=.45f;ammo=Math.min(12,ammo+2);event=2;}
        if(life>hp){event=4;blink=.4f;}
        if(x>26&&x<28&&h<.14f&&Math.abs(z-7)>2.35f){if(oldX<=26||oldX>=28){x=oldX;vx=0;cue("Cruza por el puente");}
            else{z=Math.max(4.66f,Math.min(9.34f,oldZ));vz=0;}}
        if(!mission&&coins>=5&&range(3,7)<1){mission=true;cue("Búho · 5 bellotas de recompensa");}
        if(crest&&!rescued&&range(40.5f,4)<.95f&&h<1){
            if((enemyMask&8)!=0){rescued=true;hp=3;ammo=12;cue("Pájaro libre · salud y munición");}
            else if(notice<=0)cue("Libera al pájaro · vence a la araña");
        }
        if(crest&&pulse()>0&&Math.abs(range(45,7)-pulse())<.14f&&h<.25f)hurt();
        if(over)return;
        if(x>28&&x<40&&Math.abs(z-11)<.45f&&Math.abs(x-logX())<.59f&&h<.45f)hurt();
        if(over)return;
        for(int i=0;i<5;i++){
            if((enemyMask&(1<<i))!=0||i==4&&!crest)continue;
            float[] f=foes[i];
            if(i==0&&range(f[0],f[1])<4){f[0]+=Math.signum(x-f[0])*t;f[1]+=Math.signum(z-f[1])*t;}
            if(i==1&&buried())continue;
            if(i==2)f[0]=38+1.3f*(float)Math.sin(clock*2);
            if(i==4){f[0]=45+2.2f*(float)Math.sin(clock*1.9);f[1]=7+1.6f*(float)Math.sin(clock*3.8);}
        }
        runPhase+=Math.hypot(x-oldX,z-oldZ)*4.5;
        if(Math.hypot(inputX,inputZ)>.1f)foot=(float)Math.atan2(inputX,inputZ);
        walkAngle=turn(walkAngle,foot,t*1.8f);
        if(state!=State.CLIMB)contacts(old,t);
    }
    boolean rescued;
    float pulse(){float r=(clock%4)*2.1f;return r<3.6f?r:0;}
    boolean buried(){return Math.sin(clock*2)<-.2;}
    float logX(){return 34+5*(float)Math.sin(clock*1.1);}
}

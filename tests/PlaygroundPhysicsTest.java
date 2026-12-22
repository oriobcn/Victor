package com.victor.mascota;
public final class PlaygroundPhysicsTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void tick(PlaygroundPhysics p,int n){for(int i=0;i<n;i++)p.tick(.02f);}
    static void walkTo(Forest a,float x,float z){
        for(int i=0;i<1000;i++){
            float dx=x-a.x,dz=z-a.z;
            a.input(dx*1.6f,dz*1.6f);a.tick(.016f);
            check(a.h==0&&a.state==PlaygroundPhysics.State.GROUND,"ground only");
            if(a.range(x,z)<.09f){a.input(0,0);tick(a,12);return;}
        }
        throw new AssertionError("unreachable "+x+" "+z);
    }
    static void groundRoute(){
        Forest a=new Forest();a.shield=500;
        walkTo(a,8,3);walkTo(a,14,11);walkTo(a,20,4);
        check(a.keys==3,"ground keys");walkTo(a,22,11);check(a.opened,"chest");
        walkTo(a,25,7);walkTo(a,29,7);walkTo(a,39,9);a.press();
        check(a.inside&&a.crest,"ground seal");a.press();a.shield=500;walkTo(a,45,7);
        check(a.branch<0&&!a.tree,"no treetop requirement");
    }
    public static void main(String[] args){
        groundRoute();
        Forest arc=new Forest();arc.heading=-1.57f;arc.fire();
        float start=arc.sh;tick(arc,10);check(arc.sh>start,"projectile ascent");
        tick(arc,31);check(arc.sh==0&&arc.shot==0,"projectile landing");
        Forest duel=new Forest();
        duel.safe=100;duel.heading=1.570796f;
        for(int n=0;n<4;n++){
            duel.attack();
            for(int j=0;j<52;j++){
                duel.x=duel.mobX(0)-.81f;duel.z=duel.mobZ(0);
                tick(duel,1);
                if(j==13)check(duel.pushX[0]>.1f&&duel.lift[0]>0,"impact impulse");
                if(j<5)check(duel.health[0]==4-n,"no early damage");
            }
            check(duel.health[0]==3-n,"single strike");
            check(((duel.kills&1)!=0)==(n==3),"four hit defeat");
            check(duel.lift[0]==0,"enemy gravity");
        }
        duel=new Forest();duel.safe=100;duel.heading=-1.57f;
        duel.x=duel.mobX(0)-.95f;duel.z=5;duel.attack();tick(duel,15);check(duel.life(0)==4,"no rear hit");
        duel.spin=.25f;duel.blade=1.57f;duel.h=2;duel.contacts(2,.01f);check(duel.life(0)==4,"no high hit");
        duel.h=0;
        for(int n=0;n<5;n++){
            duel.x=duel.mobX(8)-.83f;duel.z=duel.mobZ(8);duel.spin=.225f;duel.struck=0;duel.recoil[8]=0;
            duel.contacts(0,.01f);check(duel.life(8)==4-n,"armored health");
        }
        check((duel.enemyMask&4)!=0,"armor defeat");
        duel=new Forest();duel.crouch(true);tick(duel,9);check(duel.duck>.9f,"crouch");
        duel.crouch(false);duel.input(-1,0);duel.crouch(true);tick(duel,15);
        check(duel.tumble>0&&duel.x<5&&Math.sin(duel.walkAngle)<-.9f,"roll left");
        Forest test=new Forest();
        test.x=32;test.z=2;test.h=2.7f;test.branch=0;
        tick(test,1);check(test.grace>0,"ledge grace");
        test.press();check(test.state==PlaygroundPhysics.State.JUMP&&test.vy>0,"late jump");
        test.state=PlaygroundPhysics.State.JUMP;test.h=.17f;test.x=6;test.vy=-3;
        test.press();tick(test,4);check(test.vy>0,"queued takeoff");
        test.over=true;test.keys=3;test.mask=7;test.hp=0;test.opened=true;test.pack=1;test.press();
        check(test.hp==3&&test.x==29&&test.pack==1&&test.keys==3,"checkpoint inventory");
        test.ammo=0;tick(test,109);check(test.ammo>0,"refill");
        test.crest=true;test.over=true;test.press();check(test.x==42,"last checkpoint");
        Forest f=new Forest();
        f.action();f.release();tick(f,9);float shortH=f.h;tick(f,60);f.action();tick(f,9);check(f.h>shortH,"variable jump");tick(f,60);
        f.coins=5;f.buy(1);f.action();check(f.extra()&&f.action()&&!f.extra(),"double jump");tick(f,80);
        f.keys=3;f.x=22;f.z=11;tick(f,1);check(f.opened&&!f.won,"unlock");
        f.x=31;f.z=2;f.action();f.input(0,-1);tick(f,14);float treeHold=f.h;f.input(0,0);tick(f,6);check(f.h==treeHold,"treeHold grip");f.input(0,-1);tick(f,57);check(f.treeGrip>0&&f.tree,"mantle");tick(f,23);check(f.branch==0,"tree");
        f.branch=-1;f.h=0;f.x=39;f.z=9;f.input(0,0);f.action();check(f.inside&&f.crest,"ground shrine");f.action();
        f.branch=-1;f.h=0;f.x=45;f.z=7;
        for(int j=0;j<320&&!f.won;j++){f.x=f.foes[4][0];f.z=f.foes[4][1];f.attack();tick(f,1);}
        check(f.won&&f.boss==0,"boss");
        Park park=new Park();
        park.input(0,-1);tick(park,95);park.action();tick(park,53);check(park.pulling&&!park.action(),"grip");park.input(0,0);tick(park,55);check(park.edge()==1&&!park.pulling,"stand");
        check(park.keys==1,"summit key");
        park.input(0,0);park.action();tick(park,150);
        park.x=13;park.z=10;park.vz=0;tick(park,20);
        check(park.keys==2,"spring key");
        park.state=PlaygroundPhysics.State.GROUND;park.h=park.vy=0;
        park.x=2;park.z=11;tick(park,10);check(park.x==24,"portal lock");
        park.x=23;park.z=4;tick(park,1);check(park.keys==3,"last key");
        park.x=22;park.z=11;tick(park,1);check(park.won,"treasure");
        park.action();check(!park.won&&park.keys==0&&park.collected==0,"reset");
        park.x=park.bx(0);park.z=5;park.h=.43f;park.vy=-3;park.state=PlaygroundPhysics.State.JUMP;
        tick(park,1);check(park.kills==1&&park.dust>0,"park stomp");
        PlaygroundPhysics p=new PlaygroundPhysics();
        float x=p.x,z=p.z;
        p.input(1,0);tick(p,25);check(p.x>x&&p.z==z,"right");
        x=p.x;p.input(-1,0);tick(p,50);check(p.x<x,"left");
        p.input(0,1);tick(p,35);check(p.z>z,"down");
        z=p.z;p.input(0,-1);tick(p,35);check(p.z<z,"up");
        p.input(0,0);tick(p,35);check(p.action(),"ground jump");check(!p.action(),"no double jump");
        tick(p,15);check(p.h>.35f,"jump apex");tick(p,100);check(p.state==PlaygroundPhysics.State.GROUND&&p.h==0,"floor collision");
        p.x=5;p.z=3;p.vx=p.vz=0;p.input(0,-1);
        tick(p,100);check(p.nearWall()&&p.state==PlaygroundPhysics.State.GROUND,"no auto climb");
        p.input(0,0);check(p.action(),"grab");tick(p,100);check(p.h==0,"wait at base");
        p.input(0,-1);tick(p,40);float mid=p.h;p.input(0,0);tick(p,200);
        check(p.h==mid&&mid>0&&mid<PlaygroundPhysics.WALL_HEIGHT,"hold halfway");
        p.input(0,1);tick(p,12);check(p.h<mid,"descend");
        p.input(1,0);tick(p,30);check(p.x>5,"traverse");
        p.input(0,-1);tick(p,200);p.input(0,0);tick(p,300);
        check(p.h==PlaygroundPhysics.WALL_HEIGHT&&p.state==PlaygroundPhysics.State.CLIMB,"wait on summit");
        check(p.action(),"launch");tick(p,24);
        check(p.state==PlaygroundPhysics.State.FREEFALL&&p.canopy==0,"no auto chute");
        check(p.action(),"deploy");p.input(-1,1);tick(p,20);
        check(p.canopy>.99f&&p.vy<0&&p.x<5.9f,"open and steer");
        tick(p,300);check(p.state==PlaygroundPhysics.State.GROUND&&p.h==0,"land");
        p.x=5;p.z=1.31f;p.input(0,0);p.action();p.input(0,-1);tick(p,120);p.input(0,0);p.action();
        for(int i=0;i<100;i++){tick(p,1);check(p.canopy==0&&p.h>=0,"closed canopy fall");}
        check(p.state==PlaygroundPhysics.State.GROUND,"land without opening");
        p.x=1;p.z=3;p.input(-1,0);tick(p,500);check(p.x==PlaygroundPhysics.RADIUS&&p.vx==0,"left world collision");
        Trail t=new Trail();
        t.input(1,0);for(float[] wall:Trail.walls){
            tick(t,120);check(t.state==PlaygroundPhysics.State.GROUND&&Math.abs(t.x-wall[0]+Trail.HALF)<.001f,"blocked on foot");
            t.action();tick(t,12);check(t.state==PlaygroundPhysics.State.CLIMB,"grab on jump");
            float hold=t.h;t.input(0,0);tick(t,100);check(t.h==hold,"hold");
            t.input(0,-1);tick(t,110);check(t.summit(),"top");
            t.input(1,0);t.action();tick(t,45);check(t.x>wall[1],"cross");
            tick(t,38);
        }
        t.input(-1,0);tick(t,85);t.action();tick(t,8);check(t.state==PlaygroundPhysics.State.CLIMB&&t.face==-1,"reverse grab");
        for(PlaygroundPhysics pilot:new PlaygroundPhysics[]{new Trail(),new PlaygroundPhysics()}){
            pilot.x=3;pilot.z=3;pilot.h=4;pilot.state=PlaygroundPhysics.State.FREEFALL;
            pilot.input(1,0);tick(pilot,10);pilot.action();tick(pilot,12);
            check(Math.sin(pilot.heading)>.98,"glide right");
            pilot.input(-1,0);tick(pilot,35);
            check(pilot.state==PlaygroundPhysics.State.CHUTE&&Math.sin(pilot.heading)<-.98,"glide left");
            pilot.input(0,0);tick(pilot,25);float yaw=pilot.heading;tick(pilot,5);
            check(pilot.heading==yaw&&Math.sin(yaw)<-.98,"hold last heading");
        }
        Quest q=new Quest();
        q.x=2.8f;q.hearts=2;q.action();tick(q,17);check(q.used[0]&&q.hearts==3,"flower reward");
        q.load(0);q.x=q.bug(0);q.h=.58f;q.vy=-4;q.state=PlaygroundPhysics.State.JUMP;tick(q,1);
        check(q.dead[0]&&q.vy>0&&q.dust[0]>0,"stomp");
        q.load(0);q.x=q.bug(0);tick(q,1);check(q.hearts==2,"side damage");
        for(int level=0;level<3;level++){
            q.load(level);
            for(float[] wall:q.route){
                q.x=wall[0]-.34f;q.h=0;q.state=PlaygroundPhysics.State.GROUND;q.vx=q.vy=0;
                q.input(1,0);q.action();tick(q,5);check(q.state==PlaygroundPhysics.State.CLIMB,"grab quest wall");
                q.input(0,-1);tick(q,105);check(q.summit(),"top quest wall");
                q.input(1,0);q.action();tick(q,35);check(q.x>wall[1],"clear quest wall");
            }
            q.x=32.8f;q.h=0;q.state=PlaygroundPhysics.State.GROUND;tick(q,1);
            check(q.cleared||q.finished,"goal");q.action();check(q.level==(level+1)%3,"advance");
        }
        System.out.println("PASS: four-way movement, acceleration, wall collision, climb, controlled parachute, gravity, jump and landing");
    }
}

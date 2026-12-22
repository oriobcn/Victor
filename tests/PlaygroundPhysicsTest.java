package com.victor.mascota;
public final class PlaygroundPhysicsTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void tick(PlaygroundPhysics p,int n){for(int i=0;i<n;i++)p.tick(.02f);}
    public static void main(String[] args){
        PlaygroundPhysics p=new PlaygroundPhysics();
        float x=p.x,z=p.z;
        p.input(1,0);tick(p,25);check(p.x>x&&p.z==z,"right");
        x=p.x;p.input(-1,0);tick(p,50);check(p.x<x,"left");
        p.input(0,1);tick(p,35);check(p.z>z,"down");
        z=p.z;p.input(0,-1);tick(p,35);check(p.z<z,"up");
        p.input(0,0);tick(p,35);check(p.action(),"ground jump");check(!p.action(),"no double jump");
        tick(p,15);check(p.h>.35f,"jump apex");tick(p,100);check(p.state==PlaygroundPhysics.State.GROUND&&p.h==0,"floor collision");
        p.x=5;p.z=3;p.vx=p.vz=0;p.input(0,-1);
        boolean climb=false,chute=false,open=false,land=false;
        for(int i=0;i<800;i++){
            p.tick(.02f);
            check(p.x>=PlaygroundPhysics.RADIUS&&p.x<=PlaygroundPhysics.WIDTH-PlaygroundPhysics.RADIUS&&p.z>=PlaygroundPhysics.RADIUS&&p.z<=PlaygroundPhysics.DEPTH-PlaygroundPhysics.RADIUS&&p.h>=0,"world bounds");
            if(p.state==PlaygroundPhysics.State.CLIMB)climb=true;
            if(p.state==PlaygroundPhysics.State.CHUTE){chute=true;p.input(.4f,.35f);if(p.canopy>.9f)open=true;}
            if(chute&&p.state==PlaygroundPhysics.State.GROUND){land=true;break;}
        }
        check(climb&&chute&&open&&land,"climb wall, auto launch, deploy and land");
        p.x=1;p.z=3;p.input(-1,0);tick(p,500);check(p.x==PlaygroundPhysics.RADIUS&&p.vx==0,"left world collision");
        System.out.println("PASS: four-way movement, acceleration, wall collision, climb, controlled parachute, gravity, jump and landing");
    }
}

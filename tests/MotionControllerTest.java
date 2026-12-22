package com.victor.mascota;
import java.util.Random;
import java.util.EnumSet;
public final class MotionControllerTest {
    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
    private static void tick(MotionController m, int n) {
        for (int i=0;i<n;i++) m.tick(.02f, 600, 1100, 2);
    }
    public static void main(String[] args) {
        // The airborne foot must move forward, the planted one backward.
        for(int i=1;i<1000;i++){
            float a=MotionController.TAU*i/1000f,b=MotionController.TAU*(i+1)/1000f;
            if(i<599) {
                check(MotionController.stepLift(a)==0,"planted foot at ground height");
                check(MotionController.stepForward(b)<MotionController.stepForward(a),"stance moves backward");
            } else if(i>601&&i<999) {
                check(MotionController.stepLift(a)>0,"swing foot lifted");
                check(MotionController.stepForward(b)>MotionController.stepForward(a),"airborne foot moves forward");
            }
        }
        check(Math.abs(MotionController.stepForward(0)-MotionController.stepForward(MotionController.TAU))<.001f,"seamless cycle");
        MotionController m = new MotionController(new Random(5));
        float sx=m.x, sy=m.y;
        tick(m, 65);
        check(m.x==sx && m.y==sy && m.heading==0 && m.lift==0, "initial look at camera");
        tick(m, 250);
        check(Math.hypot(m.x-sx,m.y-sy)>.02, "autonomous walk");
        boolean pause=false, sat=false, flew=false;
        EnumSet<MotionController.Activity> seen=EnumSet.noneOf(MotionController.Activity.class);
        float flightFirstX=0,flightFirstY=0;
        boolean flightStarted=false;
        for(int i=0;i<55000;i++){
            m.tick(.02f,600,1100,2);
            check(m.lift==0,"autonomous jump or rebound");
            check(m.x>=0&&m.x<=1&&m.y>=0&&m.y<=1,"screen bounds");
            if(m.gait==0&&Math.abs(Math.sin(m.heading))<.01&&Math.cos(m.heading)>.99) pause=true;
            if(m.scene==MotionController.Scene.SITTING&&m.seated==1&&m.chair==1)sat=true;
            if(m.activity!=MotionController.Activity.NONE)seen.add(m.activity);
            if(m.activity==MotionController.Activity.NONE||m.activity==MotionController.Activity.BIKE||m.activity==MotionController.Activity.SKATE||m.activity==MotionController.Activity.SCOOTER||m.activity==MotionController.Activity.DOOR)
                check(m.y==1,"walking, terrestrial riding and doors remain on floor");
            if(m.scene==MotionController.Scene.FLY){
                check(sat,"chair must precede rocket");
                check(m.rocket==1 && m.riding==1,"rocket is mounted");
                if(!flightStarted){flightFirstX=m.x;flightFirstY=m.y;flightStarted=true;}
                if(Math.hypot(m.x-flightFirstX,m.y-flightFirstY)>.09f)flew=true;
            }
        }
        check(pause,"pause and look forward");check(sat && flew && seen.size()==21,"all twenty-one activities occur");
        m.setQuiet(true);tick(m,1500);check(m.activity==MotionController.Activity.NONE,"quiet only walks");
        m.surprise();tick(m,40);check(m.activity!=MotionController.Activity.NONE,"surprise works in quiet mode");m.setQuiet(false);
        m.setManual(true);check(m.chair==0&&m.rocket==0&&m.seated==0&&m.riding==0&&m.mini==0,"manual cancels props");
        sx=m.x; sy=m.y;
        tick(m,60);
        check(m.x==sx && m.y==sy,"manual idle drift");
        m.x=.5f; m.y=1f; sx=m.x;
        m.setInput(-1,0);
        tick(m,20);
        check(m.x<sx,"left joystick move");
        m.setInput(1,0);tick(m,25);
        check(m.horizontalVelocity>0&&Math.sin(m.heading)>.9f,"brake, turn, then walk");
        m.setInput(0,0);tick(m,20);
        sx=m.x;tick(m,20);check(m.x==sx&&m.horizontalVelocity==0,"friction stops drift");
        m.setInput(0,-1);tick(m,40);check(m.x==sx&&m.y==1&&m.lift==0,"vertical joystick cannot float");
        m.setInput(0,0);
        check(m.jump(),"accepted manual jump");
        check(!m.jump(),"reject repeated mid-air jump");
        tick(m,17);check(m.lift>.60,"jump apex");
        tick(m,18);tick(m,3);
        check(m.lift==0,"landing");
        for(int i=0;i<50;i++){tick(m,1);check(m.lift==0,"no rebound");}
        m.setManual(false);check(!m.jump(),"no jump in automatic mode");
        sx=m.x;sy=m.y;
        tick(m,50);check(m.x==sx&&m.y==sy,"release resumes calm pause");
        MotionController burst=new MotionController(new Random(17));
        EnumSet<MotionController.Activity> batch=EnumSet.noneOf(MotionController.Activity.class);
        MotionController.Activity previous=MotionController.Activity.NONE;
        for(int i=0;i<63;i++){
            burst.surprise();
            check(burst.activity!=previous,"no immediate repeated scene");
            check(batch.add(burst.activity),"no repeats within activity bag");
            previous=burst.activity;
            if((i+1)%21==0){check(batch.size()==21,"all twenty-one activities in bag");batch.clear();}
        }
        MotionController edges=new MotionController(new Random(25));
        edges.setQuiet(true);
        boolean left=false,right=false,wasMoving=false;
        for(int i=0;i<18000;i++){
            float ex=edges.x;tick(edges,1);
            check(edges.y==1&&edges.lift==0,"normal walk stays on floor");
            check(edges.x>=0&&edges.x<=1,"side collision");
            left|=edges.x==0;right|=edges.x==1;wasMoving|=Math.abs(ex-edges.x)>1e-6f;
        }
        check(left&&right&&wasMoving,"floor patrol covers both extremes");
        MotionController interrupted=new MotionController(new Random(4));
        interrupted.x=.6f;interrupted.y=.25f;interrupted.setManual(true);
        check(!interrupted.jump(),"cannot jump in mid-air");
        float oldHeight=interrupted.y;tick(interrupted,20);
        check(interrupted.y>oldHeight&&interrupted.y<1,"gravity pulls interrupted flight down");
        tick(interrupted,180);check(interrupted.y==1&&interrupted.grounded(),"free fall lands on floor");
        interrupted.setInput(1,1);tick(interrupted,250);
        check(interrupted.x==1&&interrupted.y==1&&interrupted.horizontalVelocity==0,"right wall stops horizontal velocity");
        interrupted.setInput(-1,-1);tick(interrupted,250);
        check(interrupted.x==0&&interrupted.y==1&&interrupted.horizontalVelocity==0,"left wall stops horizontal velocity");
        for(float side:new float[]{0,1}){
            MotionController climb=new MotionController(new Random(33));climb.x=side;climb.y=1;
            climb.requestActivity(MotionController.Activity.PARACHUTE);
            boolean climbed=false,opened=false,landed=false,accelerated=false;float prevV=0;
            for(int i=0;i<1800;i++){
                tick(climb,1);check(climb.x>=0&&climb.x<=1&&climb.y>=0&&climb.y<=1,"climb/fall screen collision");
                if(climb.scene==MotionController.Scene.CLIMB_ASCEND&&climb.y<.5f)climbed=true;
                if(climb.scene==MotionController.Scene.PARACHUTE_DROP){
                    if(climb.fallVelocity>prevV+.01f&&climb.parachute==0)accelerated=true;
                    if(climb.parachute>.95f)opened=true;
                    prevV=climb.fallVelocity;
                }
                if(climb.scene==MotionController.Scene.PARACHUTE_LAND){check(climb.y==1&&climb.fallVelocity==0,"floor stops fall");landed=true;}
            }
            check(climbed&&opened&&accelerated&&landed,"climb, gravity, chute, landing on both sides");
        }
        PetBrain brain=new PetBrain(new Random(5));
        check(brain.interpret("Por favor, monta en bicicleta").activity==MotionController.Activity.BIKE,"Spanish bicycle command");
        check(brain.interpret("Abre la puerta").activity==MotionController.Activity.DOOR,"door command");
        check(brain.interpret("Vuela la cometa").activity==MotionController.Activity.KITE,"kite command");
        check(brain.interpret("no bailes").action==PetBrain.Action.QUIET,"negated command");
        check(brain.interpret("¿Cómo estás?").action==PetBrain.Action.REPLY,"mood reply");
        MotionController door=new MotionController(new Random(10));
        door.requestActivity(MotionController.Activity.DOOR);
        float firstDoorX=door.doorX; boolean hidden=false,secondDoor=false,exited=false;
        for(int i=0;i<800;i++){
            tick(door,1);
            if(door.petVisible==0)hidden=true;
            if(door.doorAlpha>.5f&&Math.abs(door.doorX-firstDoorX)>.3f)secondDoor=true;
            if(hidden&&door.petVisible==1&&secondDoor)exited=true;
        }
        check(hidden&&secondDoor&&exited,"door disappears and mascot exits elsewhere");
        MotionController bike=new MotionController(new Random(9));
        bike.x=.2f;bike.y=1;bike.requestActivity(MotionController.Activity.BIKE);
        tick(bike,100);check(Math.sin(bike.heading)>.4,"bike faces travel direction");
        check(bike.ridePhase>0,"pedals rotate with distance");
        check(brain.interpret("monta en patinete").activity==MotionController.Activity.SCOOTER,"scooter command distinct from skateboard");
        for(MotionController.Activity vehicle:new MotionController.Activity[]{MotionController.Activity.BIKE,MotionController.Activity.SKATE,MotionController.Activity.SCOOTER,MotionController.Activity.BALLOON,MotionController.Activity.ROCKET}){
            MotionController rider=new MotionController(new Random(5));
            rider.x=(vehicle==MotionController.Activity.BALLOON||vehicle==MotionController.Activity.ROCKET)?1f:.8f;rider.y=1f;rider.requestActivity(vehicle);
            tick(rider,120);
            check(Math.sin(rider.heading)<-.25f,"whole rider follows vehicle turning left "+vehicle);
            check(rider.ridePhase>0,"rotation tracks travel "+vehicle);
        }
        bike.setManual(true);check(bike.petVisible==1&&bike.doorAlpha==0,"manual restores visibility");
        System.out.println("PASS: 21 activities, horizontal floor patrol, stick axis, acceleration/braking, both walls, jump gravity, free fall, airborne adventure landing, parachute and vehicle yaw");
    }
}

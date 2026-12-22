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
        MotionController m = new MotionController(new Random(5));
        float sx=m.x, sy=m.y;
        tick(m, 65);
        check(m.x==sx && m.y==sy && m.heading==0 && m.lift==0, "initial look at camera");
        tick(m, 250);
        check(Math.hypot(m.x-sx,m.y-sy)>.02, "autonomous walk");
        boolean pause=false, sat=false, flew=false;
        EnumSet<MotionController.Activity> seen=EnumSet.noneOf(MotionController.Activity.class);
        float flightFirstX=0;
        boolean flightStarted=false;
        for(int i=0;i<11000;i++){
            m.tick(.02f,600,1100,2);
            check(m.lift==0,"autonomous jump or rebound");
            check(m.x>=0&&m.x<=1&&m.y>=0&&m.y<=1,"screen bounds");
            if(m.gait==0&&Math.abs(Math.sin(m.heading))<.01&&Math.cos(m.heading)>.99) pause=true;
            if(m.scene==MotionController.Scene.SITTING&&m.seated==1&&m.chair==1)sat=true;
            if(m.activity!=MotionController.Activity.NONE)seen.add(m.activity);
            if(m.scene==MotionController.Scene.FLY){
                check(sat,"chair must precede rocket");
                check(m.rocket==1 && m.riding==1,"rocket is mounted");
                if(!flightStarted){flightFirstX=m.x;flightStarted=true;}
                if(Math.abs(m.x-flightFirstX)>.09f)flew=true;
            }
        }
        check(pause,"pause and look forward");check(sat && flew && seen.size()==8,"all eight activities occur");
        m.setQuiet(true);tick(m,1500);check(m.activity==MotionController.Activity.NONE,"quiet only walks");
        m.surprise();tick(m,40);check(m.activity!=MotionController.Activity.NONE,"surprise works in quiet mode");m.setQuiet(false);
        m.setManual(true);check(m.chair==0&&m.rocket==0&&m.seated==0&&m.riding==0&&m.mini==0,"manual cancels props");
        sx=m.x; sy=m.y;
        tick(m,60);
        check(m.x==sx && m.y==sy,"manual idle drift");
        m.x=.5f; m.y=.55f; sx=m.x;
        m.setInput(-1,0);
        tick(m,20);
        check(m.x<sx,"left joystick move");
        m.setInput(0,0);
        sx=m.x;tick(m,20);check(m.x==sx,"release stops");
        check(m.jump(),"accepted manual jump");
        check(!m.jump(),"reject repeated mid-air jump");
        tick(m,17);check(m.lift>.60,"jump apex");
        tick(m,18);tick(m,2);
        check(m.lift==0,"landing");
        for(int i=0;i<50;i++){tick(m,1);check(m.lift==0,"no rebound");}
        m.setManual(false);check(!m.jump(),"no jump in automatic mode");
        sx=m.x;sy=m.y;
        tick(m,50);check(m.x==sx&&m.y==sy,"release resumes calm pause");
        MotionController burst=new MotionController(new Random(17));
        EnumSet<MotionController.Activity> batch=EnumSet.noneOf(MotionController.Activity.class);
        MotionController.Activity previous=MotionController.Activity.NONE;
        for(int i=0;i<24;i++){
            burst.surprise();
            check(burst.activity!=previous,"no immediate repeated scene");
            check(batch.add(burst.activity),"no repeats within eight activity bag");
            previous=burst.activity;
            if((i+1)%8==0){check(batch.size()==8,"all eight activities in bag");batch.clear();}
        }
        System.out.println("PASS: walking, camera pause, all eight activities, rocket flight, quiet/surprise, manual joystick and single jump without rebound");
    }
}

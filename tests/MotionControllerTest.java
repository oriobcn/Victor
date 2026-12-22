package com.victor.mascota;
import java.util.Random;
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
        boolean pause=false;
        for(int i=0;i<2000;i++){
            m.tick(.02f,600,1100,2);
            check(m.lift==0,"autonomous jump or rebound");
            check(m.x>=0&&m.x<=1&&m.y>=0&&m.y<=1,"screen bounds");
            if(m.gait==0&&Math.abs(Math.sin(m.heading))<.01&&Math.cos(m.heading)>.99) pause=true;
        }
        check(pause,"pause and look forward");
        m.setManual(true);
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
        System.out.println("PASS: walking, camera pause, manual joystick, single jump and no rebound");
    }
}

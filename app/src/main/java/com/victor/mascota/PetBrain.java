package com.victor.mascota;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Random;
import static com.victor.mascota.MotionController.Activity;

/** Small, fully local behavior/intent engine. No network or screen inspection. */
final class PetBrain {
    enum Mood { CURIOSA, JUGUETONA, TRANQUILA, CANSADA }
    enum Action { ACTIVITY, SURPRISE, QUIET, AUTO, CONTROL, JUMP, REPLY }
    static final class Reply {
        final Action action;final Activity activity;final String text;
        Reply(Action a,Activity v,String t){action=a;activity=v;text=t;}
    }
    private final Random random;
    final EnumMap<Activity,Integer> seen=new EnumMap<>(Activity.class);
    final EnumMap<Activity,Integer> requested=new EnumMap<>(Activity.class);
    int total,interactions;
    float energy=7;
    Activity last=Activity.NONE;
    PetBrain(Random r){random=r;}
    int count(EnumMap<Activity,Integer> map,Activity a){Integer n=map.get(a);return n==null?0:n;}
    void rememberRequest(Activity a){
        if(a!=Activity.NONE)requested.put(a,count(requested,a)+1);
    }
    void observe(Activity a){
        if(a==Activity.NONE)return;
        total++;last=a;seen.put(a,count(seen,a)+1);
        switch(a){
            case NAP:energy=Math.min(10,energy+4);break;
            case CHAIR:case ACORN:case FISH:energy=Math.min(10,energy+1.5f);break;
            case ROCKET:case SKATE:case DANCE:case DRUM:energy=Math.max(0,energy-1.6f);break;
            default:energy=Math.max(0,energy-.25f);
        }
    }
    Mood mood(){
        if(energy<3.2f)return Mood.CANSADA;
        if(energy>7.5f)return Mood.JUGUETONA;
        if(energy<5.4f)return Mood.TRANQUILA;
        return Mood.CURIOSA;
    }
    Activity favorite(){
        Activity f=Activity.NONE;int high=0;
        for(Activity a:Activity.values()){
            int n=count(requested,a);
            if(n>high){high=n;f=a;}
        }
        return f;
    }
    static String label(Activity a){
        switch(a){
            case CHAIR:return "la silla";case ROCKET:return "el cohete";case SKATE:return "el monopatín";
            case BUBBLES:return "las pompas";case DANCE:return "bailar";case TELESCOPE:return "las estrellas";
            case NAP:return "la siesta";case PRESENT:return "los regalos";case ACORN:return "las bellotas";
            case FISH:return "pescar";case UMBRELLA:return "el paraguas";case DRUM:return "el tambor";
            case PAINT:return "pintar";case KITE:return "la cometa";case WAVE:return "saludar";case BIKE:return "la bicicleta";case BALLOON:return "el globo";case DOOR:return "la puerta viajera";case RAIN:return "la nubecita";case SCOOTER:return "el patinete";case PARACHUTE:return "trepar y saltar en paracaídas";
            default:return "pasear";
        }
    }
    String moodText(){return mood().name().toLowerCase(Locale.ROOT);}
    String announce(Activity a){
        switch(a){
            case ROCKET:return "¡Al espacio!";case SKATE:return "¡Sobre ruedas!";case NAP:return "Un ratito...";
            case ACORN:return "¡Mi bellota!";case BUBBLES:return "¡Pompas!";case DANCE:return "¡A bailar!";
            case FISH:return "¡Pica, pica!";case KITE:return "¡Vuela!";case PAINT:return "¡Arte ardilluno!";
            case CHAIR:return "¡Qué calma!";case WAVE:return "¡Holaaa!";case DRUM:return "¡Tachán!";
            case BIKE:return "¡Pedaleo!";case BALLOON:return "¡Qué vistas!";case DOOR:return "¡Hasta la próxima puerta!";case RAIN:return "¡Menuda nube!";case SCOOTER:return "¡Patinete!";case PARACHUTE:return "¡A las alturas!";case TELESCOPE:return "¡Una estrella!";case UMBRELLA:return "¡Bajo la lluvia!";case PRESENT:return "¡Una sorpresa!";
            default:return "¡Vamos!";
        }
    }
    static String normalize(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD)
        .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]"," ").replaceAll("\\s+"," ").trim();}
    private boolean has(String text,String... words){
        String padded=" "+text+" ";
        for(String word:words)if(padded.contains(" "+word+" "))return true;return false;
    }
    private Reply activity(Activity a){rememberRequest(a);return new Reply(Action.ACTIVITY,a,announce(a));}
    private Reply reply(String text){return new Reply(Action.REPLY,Activity.NONE,text);}
    Reply interpret(String raw){
        String s=normalize(raw);interactions++; energy=Math.min(10,energy+.18f);
        if(s.isEmpty())return reply("¡Dime algo!");
        if(s.startsWith("no ")||has(s,"modo tranquilo","solo pasea","tranquila","no molestes"))
            return new Reply(Action.QUIET,Activity.NONE,"Paseo tranquilo.");
        if(has(s,"automatico","modo automatico","suelta","pasea","camina"))
            return new Reply(Action.AUTO,Activity.NONE,"¡Voy a pasear!");
        if(has(s,"control","joystick"))return new Reply(Action.CONTROL,Activity.NONE,"¡Tú mandas!");
        if(has(s,"paracaidas","trepa","trepar","escalada","escalar","sube por el borde"))return activity(Activity.PARACHUTE);
        if(has(s,"salta","salto","saltar"))return new Reply(Action.JUMP,Activity.NONE,"¡Hop!");
        if(has(s,"sorprendeme","sorpresa","algo nuevo","haz algo"))return new Reply(Action.SURPRISE,Activity.NONE,"¡Allá voy!");
        if(has(s,"como estas","estado de animo","como te sientes"))return reply("Estoy "+moodText()+".");
        if(has(s,"que haces","que estas haciendo"))return reply("Ahora: "+label(last)+".");
        if(has(s,"que te gusta","favorito","preferencia"))return reply(favorite()==Activity.NONE?"¡Me gusta explorar!":"Me pides mucho "+label(favorite())+".");
        if(has(s,"bicicleta","bici","pedalea"))return activity(Activity.BIKE);
        if(has(s,"globo","aerostatico"))return activity(Activity.BALLOON);
        if(has(s,"puerta","teletransporte","portal"))return activity(Activity.DOOR);
        if(has(s,"cometa","vuela la cometa"))return activity(Activity.KITE);
        if(has(s,"cohete","espacio","vuela"))return activity(Activity.ROCKET);
        if(has(s,"patinete","scooter"))return activity(Activity.SCOOTER);
        if(has(s,"monopatin","skate"))return activity(Activity.SKATE);
        if(has(s,"baila","baile","bailar","danza"))return activity(Activity.DANCE);
        if(has(s,"burbujas","pompas","jabon"))return activity(Activity.BUBBLES);
        if(has(s,"estrellas","telescopio","astronomia"))return activity(Activity.TELESCOPE);
        if(has(s,"duerme","dormir","siesta","dormir un rato"))return activity(Activity.NAP);
        if(has(s,"sienta","sientate","silla","descansa"))return activity(Activity.CHAIR);
        if(has(s,"regalo","regalos","confeti"))return activity(Activity.PRESENT);
        if(has(s,"bellota","bellotas","come","comer","comida"))return activity(Activity.ACORN);
        if(has(s,"pesca","pescar","pez","peces"))return activity(Activity.FISH);
        if(has(s,"paraguas"))return activity(Activity.UMBRELLA);
        if(has(s,"nube","lluvia","llueve"))return activity(Activity.RAIN);
        if(has(s,"tambor","musica","toca el tambor"))return activity(Activity.DRUM);
        if(has(s,"pinta","pintar","cuadro","arte"))return activity(Activity.PAINT);
        if(has(s,"hola","saluda","saludar","buenos dias","buenas"))return activity(Activity.WAVE);
        if(has(s,"chiste","broma"))return reply(random.nextBoolean()?"Soy una ardilla con muchas nueces y poca cobertura.":"Mi banco favorito es el de semillas.");
        if(has(s,"gracias","genial","bien hecho"))return reply("¡De nada!");
        return reply("Prueba: baila, pinta o sorpréndeme.");
    }
}

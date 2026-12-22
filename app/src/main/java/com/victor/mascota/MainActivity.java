package com.victor.mascota;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import android.text.InputFilter;
import android.graphics.Color;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private Button stage;private TextView stats;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int sp,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(sp);v.setTextColor(color);return v;}
    private void startMascot(String command){
        if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"Falta permiso de superposición",Toast.LENGTH_SHORT).show();return;}
        Intent intent=new Intent(this,PetService.class);
        if(command!=null){intent.setAction("COMMAND");intent.putExtra("message",command);}
        startForegroundService(intent);moveTaskToBack(true);
    }
    private void addSwitch(LinearLayout l,String title,String key,boolean defaultValue){
        Switch sw=new Switch(this);sw.setText(title);sw.setTextColor(0xffe6edf7);
        sw.setChecked(prefs.getBoolean(key,defaultValue));
        sw.setOnCheckedChangeListener((button,checked)->prefs.edit().putBoolean(key,checked).apply());
        l.addView(sw);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("mascota",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20),dp(26),dp(20),dp(26));l.setBackgroundColor(0xff1e1a19);
        l.addView(text("Mascota Viva",28,0xffffdca5));
        ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setImageResource(R.drawable.sumi);
        l.addView(art,new LinearLayout.LayoutParams(-1,dp(140)));
        TextView valley=text("LA SENDA DEL ARCE",13,0xffe2b36b);
        valley.setPadding(0,dp(20),0,dp(8));l.addView(valley);
        stage=new Button(this);stage.setAllCaps(false);stage.setTextSize(17);stage.setTextColor(0xfffff4dc);
        android.graphics.drawable.GradientDrawable gold=new android.graphics.drawable.GradientDrawable();
        gold.setColor(0xffac2a1c);gold.setCornerRadius(dp(18));stage.setBackground(gold);
        l.addView(stage,new LinearLayout.LayoutParams(-1,dp(60)));
        stage.setOnClickListener(v->{stopService(new Intent(this,PetService.class));startActivity(new Intent(this,PlaygroundActivity.class));});
        TextView pet=text("MASCOTA DE ESCRITORIO",13,0xffe2b36b);pet.setPadding(0,dp(28),0,0);l.addView(pet);
        TextView desc=text("Tu ardilla recorre el suelo de la pantalla y vive 21 aventuras. Puedes hablarle, controlarla y hacer que salte.",16,0xffe6edf7);
        desc.setPadding(0,dp(9),0,dp(14));l.addView(desc);
        stats=text("",13,0xffabdcd6);stats.setPadding(0,0,0,dp(12));l.addView(stats);
        EditText command=new EditText(this);command.setSingleLine(true);command.setTextColor(Color.WHITE);
        command.setHintTextColor(0xffb7c6d9);command.setHint("Ej.: saluda, bicicleta, paracaídas, puerta");command.setTextSize(15);
        command.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        l.addView(command);
        Button send=new Button(this);send.setText("Enviar orden");l.addView(send);
        send.setOnClickListener(v->{String message=command.getText().toString().trim();if(!message.isEmpty())startMascot(message);});
        l.addView(text("Preferencias",17,0xffffdca5));
        addSwitch(l,"Modo tranquilo · paseo por el suelo","quiet",false);
        addSwitch(l,"Bocadillos de conversación","bubblespeech",true);
        addSwitch(l,"Leer respuestas con voz local (si disponible)","voice",false);
        l.addView(text("Tamaño de la ardilla",14,0xffe6edf7));
        Spinner size=new Spinner(this);
        String[] names={"Compacta","Grande","Gigante"};
        int[] values={188,248,288};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);
        size.setAdapter(adapter);
        int current=PetService.preferredSizeDp(prefs);size.setSelection(current==188?0:current==288?2:1);
        size.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View item,int pos,long id){prefs.edit().putInt("size_v09",values[pos]).apply();}
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        l.addView(size);
        Button p=new Button(this);p.setText("Permitir superposición");l.addView(p);
        p.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        Button start=new Button(this);start.setText("Iniciar mascota");l.addView(start);start.setOnClickListener(v->startMascot(null));
        Button end=new Button(this);end.setText("Detener mascota");l.addView(end);end.setOnClickListener(v->stopService(new Intent(this,PetService.class)));
        TextView privacy=text("Cerebro local, sin conexión. No lee mensajes ni toca tus iconos. La voz solo funciona con una voz instalada que no requiera red.",13,0xffadbed1);
        privacy.setPadding(0,dp(14),0,0);l.addView(privacy);scroll.addView(l);setContentView(scroll);
    }
    @Override protected void onResume(){
        super.onResume();
        SharedPreferences game=getSharedPreferences("forest22",MODE_PRIVATE);
        stage.setText(game.contains("x")?"Continuar   ·   "+Integer.bitCount(game.getInt("keys",0))+"/3 llaves   ›":"Iniciar aventura   ›");
        if(stats!=null)stats.setText("Estado: "+prefs.getString("mood","curiosa")+"  •  Momentos: "+prefs.getInt("moments",0)+"\nActividad favorita solicitada: "+prefs.getString("favorite","pasear"));
    }
}

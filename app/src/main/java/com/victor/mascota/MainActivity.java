package com.victor.mascota;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import android.graphics.Color;

public class MainActivity extends Activity {
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(this);
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20),dp(26),dp(20),dp(26));
        l.setBackgroundColor(0xff182230);
        TextView title=new TextView(this);
        title.setText("Mascota Viva");
        title.setTextSize(27);
        title.setTextColor(0xffffdca5);
        l.addView(title);
        TextView desc=new TextView(this);
        desc.setText("Tu compañera de escritorio. Pasea, descansa y encuentra actividades distintas. Usa Sorpresa para pedirle una ocurrencia o Control para manejarla.");
        desc.setTextColor(0xffe6edf7);
        desc.setTextSize(16);
        desc.setPadding(0,dp(9),0,dp(14));
        l.addView(desc);
        Switch quiet=new Switch(this);
        quiet.setText("Modo tranquilo · solo paseo");
        quiet.setTextColor(0xffe6edf7);
        quiet.setChecked(getSharedPreferences("mascota",MODE_PRIVATE).getBoolean("quiet",false));
        quiet.setOnCheckedChangeListener((button,checked)->getSharedPreferences("mascota",MODE_PRIVATE).edit().putBoolean("quiet",checked).apply());
        l.addView(quiet);
        Button p=new Button(this);
        p.setText("Permitir superposición");
        l.addView(p);
        p.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        Button start=new Button(this);
        start.setText("Iniciar mascota");
        l.addView(start);
        start.setOnClickListener(v->{
            if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"Falta permiso de superposición",Toast.LENGTH_SHORT).show();return;}
            startForegroundService(new Intent(this,PetService.class));moveTaskToBack(true);
        });
        Button end=new Button(this);
        end.setText("Detener mascota");
        l.addView(end);
        end.setOnClickListener(v->stopService(new Intent(this,PetService.class)));
        TextView privacy=new TextView(this);
        privacy.setText("No lee mensajes ni toca tus iconos. Puedes detenerla en cualquier momento.");
        privacy.setTextSize(13);privacy.setTextColor(0xffadbed1);
        privacy.setPadding(0,dp(14),0,0);
        l.addView(privacy);
        scroll.addView(l);setContentView(scroll);
    }
}

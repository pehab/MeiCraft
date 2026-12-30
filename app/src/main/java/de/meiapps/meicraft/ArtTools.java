package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import android.media.*;

final class ArtTools {
    final GameView view;
    final SharedPreferences prefs;
    volatile boolean spraying;
    final long owner;
    volatile String name;
    volatile int color;
    ArtTools(GameView view){
        this.view=view;prefs=view.activity.getSharedPreferences("online-worlds",0);
        owner=prefs.getLong("artist",java.util.UUID.randomUUID().getLeastSignificantBits());
        prefs.edit().putLong("artist",owner).apply();
        name=prefs.getString("player","");color=prefs.getInt("ink",0);
    }
    static void palette(MainActivity a,LinearLayout form,EditText input){
        SharedPreferences p=a.getSharedPreferences("online-worlds",0);
        int selected=p.getInt("ink",0);
        input.setTextColor(WorldArt.COLORS[selected]);input.setBackgroundColor(0xff24303c);
        input.setPadding(16,12,16,12);
        Button[] buttons=new Button[16];
        for(int row=0;row<2;row++){
            LinearLayout strip=new LinearLayout(a);form.addView(strip);
            for(int col=0;col<8;col++){
                int i=row*8+col;
                Button b=buttons[i]=new Button(a);b.setPadding(0,0,0,0);b.setMinWidth(0);
                b.setBackgroundColor(WorldArt.COLORS[i]);b.setTextColor(i==15?0xffffffff:0xff16232c);
                b.setText(i==selected?"✓":"");b.setContentDescription(a.getString(R.string.spray_color,i+1));
                strip.addView(b,new LinearLayout.LayoutParams(0,(int)(34*a.getResources().getDisplayMetrics().density),1));
                b.setOnClickListener(v->{for(Button other:buttons)other.setText("");b.setText("✓");
                    input.setTextColor(WorldArt.COLORS[i]);p.edit().putInt("ink",i).apply();});
            }
        }
    }
    void open(){
        MainActivity a=view.activity;a.paused=true;view.clearInput();
        LinearLayout form=new LinearLayout(a);form.setOrientation(LinearLayout.VERTICAL);
        EditText input=new EditText(a);input.setSingleLine();input.setHint("Dein Spielername");
        input.setText(prefs.getString("player",""));form.addView(a.kids.dice(input,Kids.PLAYERS,true));palette(a,form,input);
        TextView hint=new TextView(a);hint.setText(R.string.spray_instructions);
        form.addView(hint);
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog d=new Kids.Builder(a).setTitle("Sprühdose · Name und Farbe").setView(scroll)
            .setPositiveButton("Sprühen",null).setNeutralButton("Nur speichern",null).setNegativeButton("Zurück",null)
            .setOnDismissListener(dialog->a.resumePlay()).create();
        d.show();
        for(int id:new int[]{-1,-3})d.getButton(id).setOnClickListener(v->{
            try{
                if("/999".equals(input.getText().toString().trim())){
                    World current=view.world;
                    if(current.online){
                        OnlineSession session=a.online==null?null:a.online.session;
                        if(session==null||session.world!=current){input.setError("Welt noch nicht verbunden");return;}
                        if(!session.owner()){input.setError("Nur in eigenen Online-Welten verfügbar");return;}
                        session.progressAction(Story.TEST_SUPPLIES);
                    }else if(current.story){
                        synchronized(current){
                            view.message(current.progress.craft(Story.TEST_SUPPLIES));
                            current.revision++;
                        }
                        a.save();
                    }else view.message("Im Kreativmodus hast du unbegrenzt Material");
                    spraying=false;d.dismiss();return;
                }
                name=OnlineWorld.playerName(input.getText().toString());color=prefs.getInt("ink",0);
                prefs.edit().putString("player",name).apply();
                if(view.world.online&&a.online.session!=null)a.online.session.playerName=name;
                spraying=id==-1;if(spraying)view.rail.tool=-1;d.dismiss();
                if(spraying)view.message(view.lookOnly?"Zum Sprühen den Baumodus wählen":"Sprühdose · + sprühen / − entfernen");
            }catch(IllegalArgumentException ex){input.setError(ex.getMessage());}
        });
    }
    long now(){
        OnlineSession s=view.activity.online==null?null:view.activity.online.session;
        return System.currentTimeMillis()+(s!=null&&s.modern instanceof OnlineV6&&((OnlineV6)s.modern).db!=null?((OnlineV6)s.modern).db.serverOffset:0);
    }
    void paint(World w,int[] hit,boolean add){
        int x=hit[0],y=hit[1],z=hit[2],face=-1;
        for(int i=0;i<6;i++){
            int[] n=WorldArt.NORMAL[i];if(hit[3]-x==n[0]&&hit[4]-y==n[1]&&hit[5]-z==n[2])face=i;
        }
        if(face<0||!w.solid(x,y,z)||y==0){view.message("Eine feste Blockseite anvisieren");return;}
        int key=w.idx(x,y,z);
        WorldArt.Mark old=w.art.marks.get(key);
        if(w.home.reserved(w,x,y,z)||w.online&&w.art.reserved(x,y,z)||w.mechanics.at(w,x,y,z)!=null||old!=null&&(old.gate()||old.owner!=owner)){view.message("Dieser Block ist schon belegt");return;}
        if(!add&&(old==null||old.face!=face)){view.message("Hier ist kein eigenes Graffiti");return;}
        WorldArt.Mark m=new WorldArt.Mark(x,y,z,w.get(x,y,z),face,now(),owner,name,color);
        if(w.online){submit(m,add);return;}
        if(add)w.art.put(w,m);else{w.art.marks.remove(key);w.revision++;}
        view.message(add?"Graffiti · 24 Stunden":"Graffiti entfernt");
    }
    boolean water(World w,int x,int y,int z){
        WorldArt.Mark m=w.art.frame(w,x,y,z,now());if(m==null)return false;
        if(w.home.reserved(w,m.x,m.y,m.z)||w.tracks.get(w,m.x,m.y,m.z)!=null||w.art.marks.containsKey(w.idx(m.x,m.y,m.z))||w.mechanics.at(w,m.x,m.y,m.z)!=null){view.message("Adressstein schon belegt");return true;}
        if(w.online){submit(m,true);return true;}
        if(w.story){String error=OnlineInventory.place(w.progress,10);if(!error.isEmpty()){view.message(error);return true;}}
        w.art.put(w,m);view.message("Portal · "+World.NAMES[m.type]);sound();return true;
    }
    void submit(WorldArt.Mark m,boolean add){
        OnlineSession s=view.activity.online.session;
        if(s==null||!(s.modern instanceof OnlineV6)||!((OnlineV6)s.modern).activated){view.message("Aktuelle Online-Welt erforderlich");return;}
        ((OnlineV6)s.modern).mark(m,add);
    }
    void sound(){
        view.activity.handler.post(()->{
            try{ToneGenerator tone=new ToneGenerator(AudioManager.STREAM_MUSIC,35);
                tone.startTone(ToneGenerator.TONE_PROP_ACK,180);view.activity.handler.postDelayed(tone::release,300);
            }catch(RuntimeException ignored){}
        });
    }
    long flash;
    boolean ready(World w,OnlineSession s){
        w.art.refresh(w,now());
        return !w.art.gates.isEmpty()&&(!w.online||s!=null&&s.healthy&&!s.streaming&&s.readyRegions.size()==s.side*s.side);
    }
    boolean cross(World w,float vx,float vy,float vz){
        int result=w.art.travel(w,vx,vy,vz);
        if(result<0)view.message("Portalausgang blockiert");
        if(result<=0)return false;
        view.velocityY=w.art.exitY;
        view.pushY=w.flying?w.art.exitY:0;
        view.pushX=w.art.exitX;view.pushZ=w.art.exitZ;
        view.grounded=false;view.clearInput();
        flash=System.currentTimeMillis()+360;sound();view.message("Portal · "+World.NAMES[result]);
        return true;
    }
}
